"""Regras que transformam clientes e contratos em insights.

Cada regra é uma função que recebe tabelas do pandas (DataFrame) e devolve uma lista de
insights no formato que main.gravar_insights grava:

    {"tipo": "anomalia" | "risco" | "oportunidade",
     "descricao": "texto que o consultor lê no painel",
     "clienteId": 3,
     "contratoId": 7 ou None}

Tipos:
  anomalia     -> um número muito diferente do normal (pede investigação)
  risco        -> algo que pode virar problema (pede ação)
  oportunidade -> algo que pode virar receita (pede conversa com o cliente)
"""

import math
from datetime import date

import pandas as pd

import previsao

# Status de contrato, iguais aos do backend (Contrato.java).
PENDENTE, ATIVO, ENCERRADO = 0, 1, 2

# Quantos dias um contrato pode ficar pendente antes de virar risco.
DIAS_PENDENTE_LIMITE = 30

# Um segmento precisa de pelo menos este número de clientes para falar em "fora do padrão".
# Com 2 ou 3 clientes, qualquer diferença pareceria anomalia.
MINIMO_POR_SEGMENTO = 4

# ---------- limiares das regras novas (combinados com o usuário) ----------
# Venda cruzada: o serviço precisa estar em pelo menos 60% dos pares, e o grupo precisa de 3 pares.
VENDA_CRUZADA_PARCELA = 0.60
VENDA_CRUZADA_MINIMO_PARES = 3
VENDA_CRUZADA_MAXIMO_POR_CLIENTE = 2   # para um cliente não virar uma lista de 10 sugestões
# Pareto: alerta quando os 20% maiores clientes passam de 70% da receita.
PARETO_PARCELA_CLIENTES = 0.20
PARETO_LIMITE_RECEITA = 0.70
# Dependência: um consultor com mais de 40% da receita.
DEPENDENCIA_LIMITE = 0.40
# Carteira parada: consultor com acesso que não envia planilha há mais de 30 dias.
DIAS_SEM_ENVIO_LIMITE = 30
# Tendência: variação de 20% ou mais entre os últimos 3 meses e os 3 anteriores.
TENDENCIA_LIMITE = 0.20
# Sinal de previsão: a previsão para daqui a 6 meses muda 10% ou mais em relação à média dos
# últimos 3 meses, e o método errou no máximo 20% no teste com o passado. Previsão que errou
# mais que isso continua no gráfico (com o erro à vista), mas não vira alerta.
PREVISAO_LIMITE = 0.10
PREVISAO_ERRO_MAXIMO = 20.0

MESES_PT = ["janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho",
            "agosto", "setembro", "outubro", "novembro", "dezembro"]


def _moeda(valor: float) -> str:
    """150000.0 -> 'R$ 150.000' (formato brasileiro, sem centavos)."""
    return "R$ " + f"{valor:,.0f}".replace(",", ".")


def _quanto(linha) -> str:
    """Como citar o faturamento do cliente: a faixa da planilha, ou o valor exato quando existir."""
    if isinstance(linha.faixaFaturamento, str) and linha.faixaFaturamento:
        return f'na faixa "{linha.faixaFaturamento}"'
    return f"de {_moeda(linha.valor)}"


def _pct(fracao: float) -> str:
    """0.523 -> '52%'."""
    return f"{round(fracao * 100)}%"


def _insight(tipo, descricao, cliente_id=None, contrato_id=None) -> dict:
    # int(...) porque o pandas guarda números como numpy.int64, que o json não sabe converter.
    # cliente_id None = sinal sobre a carteira inteira (a tela mostra "Carteira").
    # [:255]: o banco guarda a descrição em VARCHAR(255).
    return {
        "tipo": tipo,
        "descricao": descricao[:255],
        "clienteId": None if cliente_id is None else int(cliente_id),
        "contratoId": None if contrato_id is None else int(contrato_id),
    }


def faturamento_fora_do_padrao(clientes: pd.DataFrame) -> list:
    """ANOMALIA: faturamento muito acima ou muito abaixo dos outros clientes do mesmo segmento.

    Usa o método do IQR (intervalo interquartil), o mesmo dos gráficos de caixa (boxplot):
      Q1 = valor abaixo do qual estão 25% dos clientes
      Q3 = valor abaixo do qual estão 75% dos clientes
      IQR = Q3 - Q1  (a "largura" do meio da distribuição)
      fora do padrão = acima de Q3 + 1,5 * IQR  ou  abaixo de Q1 - 1,5 * IQR
    Usamos IQR e não média porque a média é puxada pelo próprio valor estranho que queremos achar.

    A coluna "valor" é o faturamento exato ou, quando a planilha só traz a faixa, a referência da faixa
    calculada na limpeza (limpeza.faixa_referencia, coluna faixa_ordem). Com faixas, a regra acha clientes numa faixa muito acima dos vizinhos.
    """
    resultado = []
    com_faturamento = clientes.dropna(subset=["valor"])

    # groupby separa a tabela por segmento; cada "grupo" é um DataFrame só com aquele segmento.
    for segmento, grupo in com_faturamento.groupby("segmento"):
        if len(grupo) < MINIMO_POR_SEGMENTO:
            continue
        q1 = grupo["valor"].quantile(0.25)
        q3 = grupo["valor"].quantile(0.75)
        iqr = q3 - q1
        limite_alto = q3 + 1.5 * iqr
        limite_baixo = q1 - 1.5 * iqr

        # itertuples() percorre as linhas; cada linha vira um objeto com .id, .nome, .faturamento...
        for linha in grupo.itertuples():
            if linha.valor > limite_alto:
                direcao = "acima"
            elif linha.valor < limite_baixo:
                direcao = "abaixo"
            else:
                continue
            resultado.append(_insight(
                "anomalia",
                f"Faturamento {_quanto(linha)}, muito {direcao} do padrão de {segmento}. "
                "Confira se o dado está certo.",
                linha.id,
            ))
    return resultado


def contratos_pendentes_antigos(contratos: pd.DataFrame, hoje: date) -> list:
    """RISCO: contrato parado em "pendente" há mais de DIAS_PENDENTE_LIMITE dias."""
    resultado = []
    pendentes = contratos[contratos["status"] == PENDENTE]
    for linha in pendentes.itertuples():
        dias = (hoje - linha.dataInicio).days
        if dias > DIAS_PENDENTE_LIMITE:
            resultado.append(_insight(
                "risco",
                f"Contrato de {_moeda(linha.valor)} pendente há {dias} dias. Retome a negociação.",
                linha.clienteId,
                linha.id,
            ))
    return resultado


def nivel_a_sem_contrato_ativo(clientes: pd.DataFrame, contratos: pd.DataFrame) -> list:
    """RISCO: cliente de nível A (o mais importante) sem nenhum contrato ativo."""
    # set() com os ids de clientes que têm pelo menos um contrato ativo.
    com_ativo = set(contratos.loc[contratos["status"] == ATIVO, "clienteId"])
    resultado = []
    nivel_a = clientes[clientes["nivel"] == "A"]
    for linha in nivel_a.itertuples():
        if linha.id not in com_ativo:
            resultado.append(_insight(
                "risco",
                "Cliente nível A sem nenhum contrato ativo. Risco de perder o cliente.",
                linha.id,
            ))
    return resultado


def nivel_baixo_faturamento_alto(clientes: pd.DataFrame) -> list:
    """OPORTUNIDADE: cliente nível C que fatura entre os 25% maiores da carteira.

    Provavelmente está classificado abaixo do que vale: pode receber atenção (e serviços) de nível A ou B.
    """
    com_faturamento = clientes.dropna(subset=["valor"])
    if com_faturamento.empty:
        return []
    corte = com_faturamento["valor"].quantile(0.75)  # 75% da carteira fatura menos que isso
    candidatos = com_faturamento[(com_faturamento["nivel"] == "C") & (com_faturamento["valor"] >= corte)]
    return [
        _insight(
            "oportunidade",
            f"Nível C com faturamento {_quanto(linha)}, entre os 25% maiores da carteira. "
            "Avalie reclassificar o cliente.",
            linha.id,
        )
        for linha in candidatos.itertuples()
    ]


# =====================================================================
# Regras novas: receita, carteira e tempo
# =====================================================================

def _receita_por_cliente(clientes: pd.DataFrame, contratos: pd.DataFrame) -> pd.Series:
    """Receita mensal ativa de cada cliente (soma dos contratos ativos). Cliente sem contrato = 0."""
    ativos = contratos[contratos["status"] == ATIVO]
    receita = ativos.groupby("clienteId")["valor"].sum()
    # reindex: todo cliente aparece, inclusive quem não tem contrato (fill_value=0).
    return receita.reindex(clientes["id"], fill_value=0.0)


def venda_cruzada(clientes: pd.DataFrame, servicos: pd.DataFrame) -> list:
    """OPORTUNIDADE: a maioria dos "pares" do cliente tem um serviço que ele não tem.

    Pares = clientes do mesmo segmento e do mesmo nível (negócios parecidos, do mesmo porte).
    Se 60% ou mais dos pares contratam, por exemplo, Firewall gerenciado, um par que não contrata
    é a conversa de venda mais fácil da carteira.
    """
    if servicos.empty:
        return []
    # cliente -> conjunto de serviços dele
    tem = servicos.groupby("clienteId")["nome"].apply(set).to_dict()
    resultado = []
    for (segmento, nivel), grupo in clientes.groupby(["segmento", "nivel"]):
        pares = len(grupo) - 1
        if pares < VENDA_CRUZADA_MINIMO_PARES:
            continue
        for linha in grupo.itertuples():
            meus = tem.get(linha.id, set())
            # Quantos dos OUTROS clientes do grupo têm cada serviço.
            contagem = {}
            for outro in grupo["id"]:
                if outro == linha.id:
                    continue
                for servico in tem.get(outro, set()):
                    contagem[servico] = contagem.get(servico, 0) + 1
            sugestoes = sorted(
                ((qtd, servico) for servico, qtd in contagem.items()
                 if servico not in meus and qtd / pares >= VENDA_CRUZADA_PARCELA),
                reverse=True,
            )[:VENDA_CRUZADA_MAXIMO_POR_CLIENTE]
            for qtd, servico in sugestoes:
                resultado.append(_insight(
                    "oportunidade",
                    f"Venda cruzada: {qtd} de {pares} clientes de {segmento} nível {nivel} têm "
                    f"{servico}; este cliente ainda não.",
                    linha.id,
                ))
    return resultado


def concentracao_de_receita(clientes: pd.DataFrame, contratos: pd.DataFrame) -> list:
    """RISCO (carteira): poucos clientes respondem por quase toda a receita (princípio de Pareto).

    Ex.: os 20% maiores clientes somam 78% da receita. Perder um deles derruba o resultado do mês.
    """
    receita = _receita_por_cliente(clientes, contratos).sort_values(ascending=False)
    total = receita.sum()
    if total <= 0 or len(receita) < 5:
        return []
    maiores = max(1, math.ceil(len(receita) * PARETO_PARCELA_CLIENTES))
    parcela = receita.iloc[:maiores].sum() / total
    if parcela < PARETO_LIMITE_RECEITA:
        return []
    return [_insight(
        "risco",
        f"Concentração: os {maiores} maiores clientes ({_pct(PARETO_PARCELA_CLIENTES)} da carteira) "
        f"somam {_pct(parcela)} da receita mensal ativa. Perder um deles pesa muito no resultado.",
    )]


def ticket_incoerente(clientes: pd.DataFrame, contratos: pd.DataFrame) -> list:
    """O valor que o cliente paga não combina com o nível dele.

    RISCO: cliente A que paga menos que a média do nível B (o nível ou o contrato estão errados).
    OPORTUNIDADE: cliente C que paga mais que a média do nível A (já se comporta como A).
    Média do nível = receita do nível / clientes do nível (a mesma conta da tela de Cenários).
    """
    tabela = clientes.assign(receita=_receita_por_cliente(clientes, contratos).to_numpy())
    media = tabela.groupby("nivel")["receita"].mean()
    media_a, media_b = media.get("A", 0.0), media.get("B", 0.0)
    resultado = []
    for linha in tabela.itertuples():
        # receita 0 em nível A já é coberta pela regra "nível A sem contrato ativo".
        if linha.nivel == "A" and 0 < linha.receita < media_b:
            resultado.append(_insight(
                "risco",
                f"Nível A pagando {_moeda(linha.receita)} por mês, abaixo da média do nível B "
                f"({_moeda(media_b)}). Revise o contrato ou o nível do cliente.",
                linha.id,
            ))
        elif linha.nivel == "C" and media_a > 0 and linha.receita > media_a:
            resultado.append(_insight(
                "oportunidade",
                f"Nível C pagando {_moeda(linha.receita)} por mês, acima da média do nível A "
                f"({_moeda(media_a)}). Avalie reclassificar para A.",
                linha.id,
            ))
    return resultado


def dependencia_de_consultor(clientes: pd.DataFrame, contratos: pd.DataFrame) -> list:
    """RISCO (carteira): um consultor concentra boa parte da receita.

    Se ele sair, adoecer ou tirar férias, essa receita fica sem ninguém olhando.
    """
    tabela = clientes.assign(receita=_receita_por_cliente(clientes, contratos).to_numpy())
    por_consultor = tabela.dropna(subset=["consultor"]).groupby("consultor")["receita"].sum()
    total = por_consultor.sum()
    if total <= 0 or len(por_consultor) < 2:
        return []
    return [
        _insight(
            "risco",
            f"Dependência: {nome} concentra {_pct(receita / total)} da receita mensal ativa. "
            "Divida o relacionamento dos maiores clientes com outro consultor.",
        )
        for nome, receita in por_consultor.items()
        if receita / total > DEPENDENCIA_LIMITE
    ]


def carteira_parada(consultores: list, hoje: date) -> list:
    """RISCO (carteira): consultor com acesso ao sistema que não atualiza a carteira há mais de 30 dias.

    Só quem tem login entra: consultor sem acesso não consegue enviar planilha.
    """
    resultado = []
    for c in consultores:
        if not c.get("login"):
            continue
        ultimo = c.get("ultimoEnvio")
        if ultimo is None:
            texto = f"{c['nome']} tem acesso ao Kairós, mas nunca enviou uma planilha."
        else:
            dias = (hoje - pd.Timestamp(ultimo).date()).days
            if dias <= DIAS_SEM_ENVIO_LIMITE:
                continue
            texto = f"{c['nome']} não envia planilha há {dias} dias. A carteira dele pode estar desatualizada."
        resultado.append(_insight("risco", texto))
    return resultado


def tendencias(series: list, mes_atual: pd.Period) -> list:
    """Compara os últimos 3 meses com os 3 anteriores.

    Olha os novos contratos da carteira e a receita de cada segmento. Queda de 20% ou mais = RISCO;
    alta de 20% ou mais = OPORTUNIDADE (o que está funcionando ali pode ser repetido em outro lugar).
    """
    resultado = []
    for serie in series:
        if serie["recorte"] == "carteira" and serie["metrica"] == "novos_contratos":
            nome = "O número de novos contratos por mês"
        elif serie["recorte"] == "segmento" and serie["metrica"] == "receita_ativa":
            nome = f"Receita mensal de {serie['chave']}"
        else:
            continue
        valores = previsao.serie_mensal(serie, mes_atual)
        if len(valores) < 6:
            continue
        recentes, anteriores = valores.iloc[-3:].mean(), valores.iloc[-6:-3].mean()
        if anteriores <= 0:
            continue
        variacao = recentes / anteriores - 1
        if abs(variacao) < TENDENCIA_LIMITE:
            continue
        verbo = "caiu" if variacao < 0 else "subiu"
        resultado.append(_insight(
            "risco" if variacao < 0 else "oportunidade",
            f"Tendência: {nome[0].lower() + nome[1:]} {verbo} {_pct(abs(variacao))} "
            "nos últimos 3 meses, comparado aos 3 anteriores.",
        ))
    return resultado


def sinais_de_previsao(previsoes: list, series: list, mes_atual: pd.Period) -> list:
    """A previsão principal de daqui a 6 meses muda 10% ou mais em relação aos últimos 3 meses.

    Compara com a MÉDIA dos últimos 3 meses, e não com o último mês: em contagens pequenas
    (1 contrato num mês, 3 no outro) um mês sozinho faria qualquer previsão parecer uma revolução.
    """
    # Nomes no singular ("a receita", "o número de"), para o verbo concordar: "sobe", "cai".
    nomes = {"receita_ativa": "a receita mensal ativa", "novos_contratos": "o número de novos contratos por mês",
             "clientes_ativos": "o número de clientes com contrato ativo"}
    resultado = []
    for serie in series:
        principais = [p for p in previsoes if p["principal"] and (p["recorte"], p["chave"], p["metrica"])
                      == (serie["recorte"], serie["chave"], serie["metrica"])]
        if not principais:
            continue
        final = max(principais, key=lambda p: p["mes"])
        if final["erro"] is None or final["erro"] > PREVISAO_ERRO_MAXIMO:
            continue
        base = previsao.serie_mensal(serie, mes_atual).iloc[-3:].mean()
        if base <= 0:
            continue
        variacao = final["valor"] / base - 1
        if abs(variacao) < PREVISAO_LIMITE:
            continue
        nome = nomes.get(serie["metrica"], serie["metrica"])
        if serie["recorte"] == "segmento":
            nome += f" de {serie['chave']}"
        mes = pd.Period(final["mes"], freq="M")
        erro = "" if final["erro"] is None else f", erro de {final['erro']:.0f}% no teste"
        resultado.append(_insight(
            "risco" if variacao < 0 else "oportunidade",
            f"Previsão: {nome} {'cai' if variacao < 0 else 'sobe'} {_pct(abs(variacao))} até "
            f"{MESES_PT[mes.month - 1]}/{mes.year} ({previsao.NOMES[final['metodo']]}{erro}).",
        ))
    return resultado


def gerar(clientes: list, contratos: list, hoje: date | None = None, servicos: list | None = None,
          series: list | None = None, consultores: list | None = None, previsoes: list | None = None) -> list:
    """Roda todas as regras e devolve a lista completa de insights.

    clientes, contratos etc. chegam como listas de dicionários (main.carregar_clientes etc.).
    servicos, series, consultores e previsoes são opcionais: sem eles, as regras que dependem
    deles não rodam (os testes antigos chamam só com clientes e contratos).
    """
    hoje = hoje or date.today()
    mes_atual = pd.Period(hoje, freq="M")

    # DataFrame = tabela do pandas. Cada dicionário vira uma linha; cada chave, uma coluna.
    tabela_clientes = pd.DataFrame(
        clientes, columns=["id", "nome", "segmento", "nivel", "faturamento", "faixaFaturamento", "faixaOrdem", "consultor"]
    )
    # O consultor pode vir como texto (o nome) ou como objeto {"id", "nome"}; aqui só o nome interessa.
    tabela_clientes["consultor"] = tabela_clientes["consultor"].map(
        lambda c: c.get("nome") if isinstance(c, dict) else c)
    tabela_contratos = pd.DataFrame(contratos, columns=["id", "clienteId", "dataInicio", "valor", "status"])
    tabela_servicos = pd.DataFrame(servicos or [], columns=["clienteId", "categoria", "nome"])

    # Datas podem vir como texto ("2026-05-20") ou date; convertemos para date para poder subtrair.
    tabela_contratos["dataInicio"] = pd.to_datetime(tabela_contratos["dataInicio"]).dt.date
    # Faturamento pode vir vazio (None); to_numeric transforma em número e vazio em NaN.
    # "valor" = faturamento exato; onde ele falta, a referência da faixa (fillna preenche os NaN).
    tabela_clientes["valor"] = pd.to_numeric(tabela_clientes["faturamento"]).fillna(
        pd.to_numeric(tabela_clientes["faixaOrdem"])
    )

    return (
        faturamento_fora_do_padrao(tabela_clientes)
        + contratos_pendentes_antigos(tabela_contratos, hoje)
        + nivel_a_sem_contrato_ativo(tabela_clientes, tabela_contratos)
        + nivel_baixo_faturamento_alto(tabela_clientes)
        + venda_cruzada(tabela_clientes, tabela_servicos)
        + concentracao_de_receita(tabela_clientes, tabela_contratos)
        + ticket_incoerente(tabela_clientes, tabela_contratos)
        + dependencia_de_consultor(tabela_clientes, tabela_contratos)
        + carteira_parada(consultores or [], hoje)
        + tendencias(series or [], mes_atual)
        + sinais_de_previsao(previsoes or [], series or [], mes_atual)
    )
