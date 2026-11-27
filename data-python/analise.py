"""Estatística descritiva da carteira: média, mediana, desvio padrão, amplitude, coeficiente de variação e quartis.

Rota: GET /analise/estatisticas (o backend repassa em GET /api/analise/estatisticas, e a tela de
Inteligência mostra). Também é usada pelas regras de sinais (insights.py), que precisam dos quartis.

O que cada número diz, com a receita mensal dos clientes [1.000, 2.000, 3.000, 10.000]:
    média         4.000   soma / quantidade. Puxada para cima por um valor muito grande.
    mediana       2.500   o valor do meio com a lista em ordem. Não se deixa puxar pelo cliente gigante.
    desvio padrão 4.082   o quanto os valores se espalham em volta da média (desvio amostral, n - 1).
    amplitude     9.000   maior - menor.
    CV            102%    desvio / média. Acima de ~30% a carteira é desigual: a média sozinha engana.
    Q1, Q2, Q3    1.750, 2.500, 4.750   abaixo deles ficam 25%, 50% e 75% dos clientes.
    IQR           3.000   Q3 - Q1: a largura do "meio" da carteira (base da regra de anomalia).
"""

import pandas as pd

import banco
from fotografia import receita_por_cliente


def resumo(valores) -> dict | None:
    """As estatísticas de uma lista de números. Vazio -> None."""
    serie = pd.Series(valores, dtype=float).dropna()
    if serie.empty:
        return None
    media = serie.mean()
    # std() do pandas usa n - 1 (desvio amostral). Com um valor só, não há espalhamento: 0.
    desvio = float(serie.std()) if len(serie) > 1 else 0.0
    q1, q2, q3 = serie.quantile([0.25, 0.5, 0.75])
    return {
        "quantidade": int(len(serie)),
        "media": round(float(media), 2),
        "mediana": round(float(serie.median()), 2),
        "desvioPadrao": round(desvio, 2),
        "minimo": round(float(serie.min()), 2),
        "maximo": round(float(serie.max()), 2),
        "amplitude": round(float(serie.max() - serie.min()), 2),
        # CV em %: só faz sentido com média positiva.
        "coeficienteVariacao": round(desvio / media * 100, 1) if media > 0 else None,
        "q1": round(float(q1), 2),
        "q2": round(float(q2), 2),
        "q3": round(float(q3), 2),
        "iqr": round(float(q3 - q1), 2),
    }


def estatisticas() -> list[dict]:
    """As estatísticas da carteira inteira e de cada segmento, para duas medidas:

    receita_mensal  = quanto cada cliente paga por mês (soma dos contratos ativos; quem não paga entra com 0);
    faturamento     = faturamento anual do cliente (o exato, ou a referência da faixa da planilha).
    """
    clientes = banco.ler("SELECT id, segmento, faturamento, faixa_ordem FROM clientes")
    if clientes.empty:
        return []
    receita = receita_por_cliente(clientes["id"])
    tabela = clientes.assign(
        receita_mensal=receita.to_numpy(),
        faturamento=pd.to_numeric(clientes["faturamento"]).fillna(pd.to_numeric(clientes["faixa_ordem"])),
    )
    resultado = []
    grupos = [("carteira", "", tabela)] + [("segmento", nome, grupo) for nome, grupo in tabela.groupby("segmento")]
    for recorte, chave, grupo in grupos:
        for medida in ("receita_mensal", "faturamento"):
            numeros = resumo(grupo[medida])
            if numeros:
                resultado.append({"recorte": recorte, "chave": chave, "medida": medida, **numeros})
    return resultado
