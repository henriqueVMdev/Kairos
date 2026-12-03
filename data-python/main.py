"""Pipeline do Kairós: o que acontece com um lote de planilha e como os sinais são recalculados.

    processar_lote(...)   limpeza.py -> carteira.py (grava no banco) -> fotografia do dia
    recalcular()          fotografia do dia -> previsao.py (6 meses) -> insights.py (11 regras) -> grava

O api.py chama as duas funções (o recálculo roda em segundo plano depois de cada lote).
Também dá para recalcular à mão, com o banco ligado:
    cd data-python
    .venv/bin/python main.py          (Windows: .venv\\Scripts\\python main.py)
"""

import threading
from collections import Counter
from datetime import date

import pandas as pd
from sqlalchemy import delete

import banco
import carteira
import config
import exemplos
import fotografia
import insights
import previsao
from banco import Insight, Previsao

# Um recálculo de cada vez: dois envios seguidos não rodam duas análises ao mesmo tempo.
_trava = threading.Lock()


def processar_lote(nome_arquivo: str | None, consultor_id: int | None, linhas: list[dict]) -> dict:
    """Limpa e grava a planilha numa transação só. Devolve {criados, atualizados, descartados}."""
    with banco.sessao() as s:
        resultado = carteira.salvar_lote(s, nome_arquivo, consultor_id, linhas)
    fotografia.registrar_hoje()  # depois do commit: a fotografia já vê a carteira nova
    if config.HISTORICO_DEMO:
        exemplos.popular_historico()  # o histórico de demonstração acompanha o tamanho da carteira
    return resultado


# ---------------------------------------------------------------------------
# Leitura da carteira no formato que insights.py e previsao.py esperam (listas de dicionários).
# ---------------------------------------------------------------------------

def _registros(tabela: pd.DataFrame) -> list[dict]:
    # astype(object) + where: troca NaN por None, que é o "vazio" do Python.
    return tabela.astype(object).where(tabela.notna(), None).to_dict("records")


def carregar_clientes() -> list[dict]:
    tabela = banco.ler("""
        SELECT c.id, c.nome, c.segmento, c.nivel, c.faturamento, c.faixa_faturamento AS "faixaFaturamento",
               c.faixa_ordem AS "faixaOrdem", co.nome AS consultor
        FROM clientes c LEFT JOIN consultor co ON co.id = c.consultor_id""")
    tabela["faturamento"] = pd.to_numeric(tabela["faturamento"], errors="coerce")  # Decimal do banco -> float
    return _registros(tabela)


def carregar_contratos() -> list[dict]:
    tabela = banco.ler("""SELECT id, cliente_id AS "clienteId", data_inicio AS "dataInicio", valor, status
                          FROM contrato""")
    return _registros(tabela)


def carregar_servicos() -> list[dict]:
    tabela = banco.ler("""SELECT cliente_id AS "clienteId", categoria, nome FROM servico
                          WHERE cliente_id IS NOT NULL""")
    return _registros(tabela)


def carregar_consultores() -> list[dict]:
    """Nome, e-mail de login (se tiver) e data do último envio de planilha de cada consultor.

    O login vem da tabela de usuários, que é do backend: aqui ela só é LIDA, nunca gravada.
    """
    consultores = banco.ler("SELECT id, nome FROM consultor")
    envios = banco.ler("""SELECT consultor_id, MAX(data_upload) AS ultimo FROM telemetria
                          GROUP BY consultor_id""")
    logins = (banco.ler("SELECT consultor_id, MIN(email) AS login FROM usuarios GROUP BY consultor_id")
              if banco.tem_tabela("usuarios") else pd.DataFrame(columns=["consultor_id", "login"]))
    ultimo = dict(zip(envios["consultor_id"], envios["ultimo"]))
    login = dict(zip(logins["consultor_id"], logins["login"]))
    return [{"nome": c.nome, "login": login.get(c.id),
             "ultimoEnvio": None if pd.isna(ultimo.get(c.id)) else str(ultimo.get(c.id))}
            for c in consultores.itertuples()]


def carregar_previsoes() -> list[dict]:
    tabela = banco.ler("""SELECT recorte, chave, metrica, metodo, principal, erro, mes, valor, inferior, superior
                          FROM previsoes ORDER BY recorte, chave, metrica, metodo, mes""")
    tabela["mes"] = pd.to_datetime(tabela["mes"]).dt.strftime("%Y-%m")
    tabela["principal"] = tabela["principal"].astype(bool)
    return _registros(tabela)


# ---------------------------------------------------------------------------
# Gravação dos resultados: cada recálculo SUBSTITUI os anteriores (são a foto mais nova, não um acréscimo).
# ---------------------------------------------------------------------------

def gravar_previsoes(previsoes: list[dict]) -> int:
    with banco.sessao() as s:
        s.execute(delete(Previsao))
        s.add_all(Previsao(recorte=p["recorte"], chave=p["chave"] or "", metrica=p["metrica"], metodo=p["metodo"],
                           principal=p["principal"], erro=p["erro"], mes=pd.Period(p["mes"], freq="M").start_time.date(),
                           valor=p["valor"], inferior=p["inferior"], superior=p["superior"], gerada_em=date.today())
                  for p in previsoes)
    return len(previsoes)


def gravar_insights(novos: list[dict]) -> int:
    with banco.sessao() as s:
        s.execute(delete(Insight))
        s.add_all(Insight(tipo=i["tipo"], descricao=i["descricao"][:255], cliente_id=i["clienteId"],
                          contrato_id=i["contratoId"], data_geracao=date.today()) for i in novos)
    return len(novos)


def recalcular() -> dict:
    """Fotografia, previsões e sinais. As previsões vêm antes: alguns sinais dependem delas."""
    with _trava:
        fotografia.registrar_hoje()
        clientes, contratos = carregar_clientes(), carregar_contratos()
        series = fotografia.series_mensais()
        previsoes = previsao.gerar(series)
        gravar_previsoes(previsoes)
        novos = insights.gerar(clientes, contratos, servicos=carregar_servicos(), series=series,
                               consultores=carregar_consultores(), previsoes=previsoes)
        gravados = gravar_insights(novos)
        principais = Counter(p["metodo"] for p in previsoes if p["principal"])
        return {"gravados": gravados, "previsoes": len(previsoes),
                "tipos": dict(Counter(i["tipo"] for i in novos)), "metodos": dict(principais)}


# Só roda quando o arquivo é executado direto (python main.py), não quando outro arquivo faz "import main".
if __name__ == "__main__":
    banco.criar_tabelas()
    resultado = recalcular()
    print(f"Sinais gravados: {resultado['gravados']} {resultado['tipos']}")
    print(f"Previsões gravadas: {resultado['previsoes']} (métodos escolhidos: {resultado['metodos']})")
