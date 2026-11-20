"""Regras que transformam clientes e contratos em insights.

Cada regra é uma função que recebe tabelas do pandas (DataFrame) e devolve uma lista de
insights no formato que a API espera:

    {"tipo": "anomalia" | "risco" | "oportunidade",
     "descricao": "texto que o consultor lê no painel",
     "clienteId": 3,
     "contratoId": 7 ou None}

Tipos:
  anomalia     -> um número muito diferente do normal (pede investigação)
  risco        -> algo que pode virar problema (pede ação)
  oportunidade -> algo que pode virar receita (pede conversa com o cliente)
"""

from datetime import date

import pandas as pd

# Status de contrato, iguais aos do backend (Contrato.java).
PENDENTE, ATIVO, ENCERRADO = 0, 1, 2

# Quantos dias um contrato pode ficar pendente antes de virar risco.
DIAS_PENDENTE_LIMITE = 30

# Um segmento precisa de pelo menos este número de clientes para falar em "fora do padrão".
# Com 2 ou 3 clientes, qualquer diferença pareceria anomalia.
MINIMO_POR_SEGMENTO = 4


def _moeda(valor: float) -> str:
    """150000.0 -> 'R$ 150.000' (formato brasileiro, sem centavos)."""
    return "R$ " + f"{valor:,.0f}".replace(",", ".")


def _quanto(linha) -> str:
    """Como citar o faturamento do cliente: a faixa da planilha, ou o valor exato quando existir."""
    if isinstance(linha.faixaFaturamento, str) and linha.faixaFaturamento:
        return f'na faixa "{linha.faixaFaturamento}"'
    return f"de {_moeda(linha.valor)}"


def _insight(tipo, descricao, cliente_id, contrato_id=None) -> dict:
    # int(...) porque o pandas guarda números como numpy.int64, que o json não sabe converter.
    return {
        "tipo": tipo,
        "descricao": descricao,
        "clienteId": int(cliente_id),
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
    calculada pelo backend (faixaOrdem). Com faixas, a regra acha clientes numa faixa muito acima dos vizinhos.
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


def gerar(clientes: list, contratos: list, hoje: date | None = None) -> list:
    """Roda todas as regras e devolve a lista completa de insights.

    clientes e contratos chegam como listas de dicionários (o JSON da API).
    """
    hoje = hoje or date.today()

    # DataFrame = tabela do pandas. Cada dicionário vira uma linha; cada chave, uma coluna.
    tabela_clientes = pd.DataFrame(
        clientes, columns=["id", "nome", "segmento", "nivel", "faturamento", "faixaFaturamento", "faixaOrdem"]
    )
    tabela_contratos = pd.DataFrame(contratos, columns=["id", "clienteId", "dataInicio", "valor", "status"])

    # A API manda datas como texto ("2026-05-20"); convertemos para date para poder subtrair.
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
    )
