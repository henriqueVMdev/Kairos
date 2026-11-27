"""Fotografia diária da carteira e séries mensais.

A planilha não tem datas, então o Kairós anota como a carteira estava em cada dia (uma "fotografia")
e, com o tempo, isso vira série para gráfico e previsão. Formato longo, uma linha por número:

    2026-11-20 | carteira  |             | receita_ativa    | 84000
    2026-11-20 | segmento  | Indústria   | clientes         | 12
    2026-11-20 | consultor | Ana Ribeiro | contratos_ativos | 4

Quando a fotografia é tirada: na subida do serviço e depois de qualquer alteração na carteira
(envio de planilha, cliente editado, contrato criado...). Uma por dia: a do dia é sempre substituída.
"""

import threading
from datetime import date

import pandas as pd
from sqlalchemy import delete

import banco
from banco import Contrato, Fotografia

CARTEIRA, SEGMENTO, NIVEL, CONSULTOR, CLIENTE = "carteira", "segmento", "nivel", "consultor", "cliente"

# Uma fotografia de cada vez: duas alterações seguidas não podem apagar a fotografia uma da outra.
# ponytail: trava só dentro deste processo; com vários servidores Python, usar trava no banco.
_trava = threading.Lock()


def _tabelas():
    clientes = banco.ler("""
        SELECT c.id, c.segmento, c.nivel, co.nome AS consultor
        FROM clientes c LEFT JOIN consultor co ON co.id = c.consultor_id""")
    contratos = banco.ler("SELECT id, cliente_id, valor, status, origem, data_inicio FROM contrato")
    contratos["data_inicio"] = pd.to_datetime(contratos["data_inicio"]).dt.date
    return clientes, contratos


def receita_por_cliente(ids) -> pd.Series:
    """Receita mensal ativa de cada cliente (soma dos contratos ativos), na ordem dos ids. Sem contrato = 0."""
    ativos = banco.ler("SELECT cliente_id, valor FROM contrato WHERE status = :ativo", ativo=Contrato.ATIVO)
    receita = ativos.groupby("cliente_id")["valor"].sum()
    return receita.reindex(list(ids), fill_value=0.0)


def calcular(dia: date) -> dict:
    """Os números da carteira num dia: {(recorte, chave, metrica): valor}. Não grava nada."""
    clientes, contratos = _tabelas()
    valores = {}
    por_cliente = {cid: grupo for cid, grupo in contratos.groupby("cliente_id")}
    vazio = contratos.iloc[0:0]

    # Por cliente: só receita e contratos ativos (é o que a ficha do cliente mostra no tempo).
    for cid in clientes["id"]:
        dele = por_cliente.get(cid, vazio)
        ativos = dele[dele["status"] == Contrato.ATIVO]
        valores[(CLIENTE, str(cid), "receita_ativa")] = float(ativos["valor"].sum())
        valores[(CLIENTE, str(cid), "contratos_ativos")] = float(len(ativos))

    tabela = clientes.assign(carteira="")
    for recorte, coluna in ((CARTEIRA, "carteira"), (SEGMENTO, "segmento"), (NIVEL, "nivel"), (CONSULTOR, "consultor")):
        # dropna: cliente sem nível (ou sem consultor) fica fora daquele recorte.
        for chave, grupo in sorted(tabela.dropna(subset=[coluna]).groupby(coluna), key=lambda g: g[0]):
            contratos_grupo = contratos[contratos["cliente_id"].isin(grupo["id"])]
            ativos = contratos_grupo[contratos_grupo["status"] == Contrato.ATIVO]
            manuais = contratos_grupo[contratos_grupo["origem"].isna()]  # os automáticos não são vendas novas
            novos = manuais[manuais["data_inicio"].map(
                lambda d: d is not None and not pd.isna(d) and (d.year, d.month) == (dia.year, dia.month) and d <= dia)]
            k = (recorte, str(chave))
            valores[(*k, "clientes")] = float(len(grupo))
            valores[(*k, "clientes_ativos")] = float(ativos["cliente_id"].nunique())
            valores[(*k, "receita_ativa")] = float(ativos["valor"].sum())
            valores[(*k, "contratos_ativos")] = float(len(ativos))
            valores[(*k, "contratos_pendentes")] = float((contratos_grupo["status"] == Contrato.PENDENTE).sum())
            valores[(*k, "contratos_encerrados")] = float((contratos_grupo["status"] == Contrato.ENCERRADO).sum())
            valores[(*k, "novos_contratos")] = float(len(novos))
    return valores


def registrar_hoje():
    """Apaga a fotografia de hoje e grava a nova."""
    with _trava:
        hoje = date.today()
        valores = calcular(hoje)
        with banco.sessao() as s:
            s.execute(delete(Fotografia).where(Fotografia.data == hoje))
            s.add_all(Fotografia(data=hoje, recorte=r, chave=c, metrica=m, valor=v, exemplo=False)
                      for (r, c, m), v in valores.items())


def series_mensais() -> list[dict]:
    """As fotografias viram séries com UM ponto por mês (a última fotografia daquele mês).

    Se o mês tem fotografia real e de exemplo, vale a real. Fica de fora o recorte por cliente.
    Formato igual ao GET /api/fotografias/mensal do backend:
        [{"recorte", "chave", "metrica", "pontos": [{"mes": "2026-11", "valor": 84000.0}]}]
    """
    fotos = banco.ler("SELECT data, recorte, chave, metrica, valor, exemplo FROM fotografias WHERE recorte <> :cliente",
                      cliente=CLIENTE)
    if fotos.empty:
        return []
    fotos["mes"] = pd.to_datetime(fotos["data"]).dt.to_period("M")
    # Ordena para que, no mesmo mês, a real venha depois da de exemplo e a data mais nova por último:
    # drop_duplicates(keep="last") fica com ela.
    fotos = fotos.sort_values(["exemplo", "data"], ascending=[False, True])
    fotos = fotos.drop_duplicates(["recorte", "chave", "metrica", "mes"], keep="last").sort_values("mes")
    series = []
    for (recorte, chave, metrica), grupo in fotos.groupby(["recorte", "chave", "metrica"], sort=True):
        series.append({"recorte": recorte, "chave": chave, "metrica": metrica,
                       "pontos": [{"mes": str(m), "valor": float(v)} for m, v in zip(grupo["mes"], grupo["valor"])]})
    return series
