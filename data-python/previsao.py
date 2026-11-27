"""Previsões de 6 meses para as séries da carteira.

De onde vêm os dados: as séries mensais das fotografias (fotografia.series_mensais).
Para onde vão: a tabela previsoes (main.gravar_previsoes); o backend lê e os gráficos mostram.

Três métodos, e o sistema escolhe o melhor com evidência:
  linear        regressão linear (mínimos quadrados): a reta que passa mais perto dos pontos.
                Segue a tendência média, ignora sazonalidade.
  holt          suavização exponencial de Holt: dá mais peso aos meses recentes e acompanha
                mudanças de tendência. Bom para séries curtas.
  holt_winters  Holt + sazonalidade de 12 meses (ex.: dezembro e janeiro sempre mais fracos).
                Precisa de 24 meses para "aprender" o padrão de cada mês.

Como escolher: TESTE COM O PASSADO (backtest). Esconde os últimos MESES_TESTE meses, treina cada
método com o resto, prevê os meses escondidos e compara com o que de fato aconteceu. O método com
menor erro médio vira o principal. Os outros também são gravados, para a tela comparar.

Faixa de incerteza (80%): valor previsto ± 1,28 × desvio dos resíduos × √h.
  resíduo = quanto o modelo errou em cada mês do histórico;
  1,28 = quantos desvios-padrão cobrem 80% de uma curva normal (do percentil 10 ao 90);
  √h = a incerteza cresce com a distância: prever 6 meses à frente é mais incerto que 1.
"""

import math
import warnings

import numpy as np
import pandas as pd
from statsmodels.tsa.holtwinters import ExponentialSmoothing, Holt

HORIZONTE = 6            # meses à frente
MESES_TESTE = 3          # meses escondidos no teste com o passado
MINIMO_MESES = 6         # menos que isso: não prevê (histórico curto demais para dizer algo)
MINIMO_HOLT = 5          # meses de treino para o Holt estimar nível e tendência
MINIMO_HOLT_WINTERS = 24 # meses de treino: 2 ciclos completos de 12 meses
Z_80 = 1.2816            # 80% da curva normal fica entre -1,28 e +1,28 desvios

NOMES = {"linear": "Regressão linear", "holt": "Holt", "holt_winters": "Holt-Winters"}

# Métricas que são "quantos aconteceram no mês" (fluxo). O mês atual ainda não acabou,
# então o número dele está incompleto e entraria como uma queda falsa: fica de fora.
METRICAS_DE_FLUXO = {"novos_contratos"}


def series_previstas(series: list) -> list:
    """Quais séries ganham previsão: receita, novos contratos e clientes ativos da carteira,
    e a receita de cada segmento."""
    escolhidas = []
    for s in series:
        carteira = s["recorte"] == "carteira" and s["metrica"] in ("receita_ativa", "novos_contratos", "clientes_ativos")
        segmento = s["recorte"] == "segmento" and s["metrica"] == "receita_ativa"
        if carteira or segmento:
            escolhidas.append(s)
    return escolhidas


def serie_mensal(serie: dict, mes_atual: pd.Period) -> pd.Series:
    """Pontos da série -> pandas Series com um valor por mês, sem buracos.

    Mês sem fotografia (o sistema ficou desligado) repete o mês anterior (ffill = forward fill).
    """
    pontos = {pd.Period(p["mes"], freq="M"): p["valor"] for p in serie["pontos"]}
    if serie["metrica"] in METRICAS_DE_FLUXO:
        pontos.pop(mes_atual, None)
    if not pontos:
        return pd.Series(dtype=float)
    meses = pd.period_range(min(pontos), max(pontos), freq="M")
    return pd.Series(pontos).reindex(meses).ffill().astype(float)


# ---------- os três métodos ----------
# Cada um recebe o histórico (array de números) e devolve (previsões, resíduos).

def _linear(y: np.ndarray, h: int):
    t = np.arange(len(y))
    # polyfit grau 1 = a reta y = a·t + b que minimiza a soma dos erros ao quadrado.
    a, b = np.polyfit(t, y, 1)
    ajustado = a * t + b
    futuro = a * np.arange(len(y), len(y) + h) + b
    return futuro, y - ajustado


def _holt(y: np.ndarray, h: int):
    # initialization_method="estimated": o statsmodels estima nível e tendência iniciais junto com
    # as taxas de suavização (alfa = peso do mês novo no nível, beta = peso na tendência).
    modelo = Holt(y, initialization_method="estimated").fit()
    return modelo.forecast(h), modelo.resid


def _holt_winters(y: np.ndarray, h: int):
    # trend="add" e seasonal="add": tendência e sazonalidade SOMADAS ao nível
    # (dezembro = nível + tendência + "efeito dezembro"). seasonal_periods=12: o ciclo é de um ano.
    modelo = ExponentialSmoothing(y, trend="add", seasonal="add", seasonal_periods=12,
                                  initialization_method="estimated").fit()
    return modelo.forecast(h), modelo.resid


METODOS = {"linear": _linear, "holt": _holt, "holt_winters": _holt_winters}


def metodos_possiveis(meses_de_treino: int) -> list:
    possiveis = ["linear"]
    if meses_de_treino >= MINIMO_HOLT:
        possiveis.append("holt")
    if meses_de_treino >= MINIMO_HOLT_WINTERS:
        possiveis.append("holt_winters")
    return possiveis


def _rodar(metodo: str, y: np.ndarray, h: int):
    """Roda um método sem deixar os avisos do statsmodels ("não convergiu"...) poluírem a saída.
    Devolve None se o método não conseguir ajustar esta série."""
    with warnings.catch_warnings():
        warnings.simplefilter("ignore")
        try:
            futuro, residuos = METODOS[metodo](y, h)
        except (ValueError, np.linalg.LinAlgError):
            return None
    futuro = np.asarray(futuro, dtype=float)
    if not np.all(np.isfinite(futuro)):
        return None
    return futuro, np.asarray(residuos, dtype=float)


def erro_no_teste(metodo: str, y: np.ndarray):
    """Erro médio percentual (MAPE) do método nos últimos MESES_TESTE meses, treinando sem eles.

    MAPE = média de |previsto - real| / |real|. Ex.: 0,04 = errou 4% em média.
    Meses com valor real 0 ficam de fora (não dá para dividir por zero).
    Devolve None quando não dá para testar.
    """
    treino, teste = y[:-MESES_TESTE], y[-MESES_TESTE:]
    if metodo not in metodos_possiveis(len(treino)):
        return None
    resultado = _rodar(metodo, treino, MESES_TESTE)
    if resultado is None:
        return None
    previsto = resultado[0]
    validos = teste != 0
    if not validos.any():
        return None
    return float(np.mean(np.abs(previsto[validos] - teste[validos]) / np.abs(teste[validos])))


def prever_serie(serie: dict, mes_atual: pd.Period) -> list:
    """Todas as previsões de uma série (um registro por método e mês), prontas para gravar."""
    historico = serie_mensal(serie, mes_atual)
    # Histórico curto demais, ou série sem nenhum valor (ex.: segmento sem receita): nada a prever.
    if len(historico) < MINIMO_MESES or not historico.any():
        return []
    y = historico.to_numpy()
    ultimo_mes = historico.index[-1]

    candidatos = []
    for metodo in metodos_possiveis(len(y) - MESES_TESTE):
        resultado = _rodar(metodo, y, HORIZONTE)
        if resultado is None:
            continue
        candidatos.append((metodo, erro_no_teste(metodo, y), *resultado))
    if not candidatos:
        return []

    # Principal = menor erro no teste. Sem erro calculável (None) vai para o fim: math.inf.
    principal = min(candidatos, key=lambda c: math.inf if c[1] is None else c[1])[0]

    registros = []
    for metodo, erro, futuro, residuos in candidatos:
        desvio = float(np.std(residuos)) if len(residuos) else 0.0
        for passo in range(1, HORIZONTE + 1):
            valor = max(0.0, float(futuro[passo - 1]))  # receita e contagens não ficam negativas
            margem = Z_80 * desvio * math.sqrt(passo)
            registros.append({
                "recorte": serie["recorte"],
                "chave": serie["chave"],
                "metrica": serie["metrica"],
                "metodo": metodo,
                "principal": metodo == principal,
                "erro": None if erro is None else round(erro * 100, 1),  # em %
                "mes": str(ultimo_mes + passo),
                "valor": round(valor, 2),
                "inferior": round(max(0.0, valor - margem), 2),
                "superior": round(valor + margem, 2),
            })
    return registros


def gerar(series: list, mes_atual: pd.Period | None = None) -> list:
    """Previsões de todas as séries escolhidas."""
    mes_atual = mes_atual or pd.Period(pd.Timestamp.today(), freq="M")
    registros = []
    for serie in series_previstas(series):
        registros += prever_serie(serie, mes_atual)
    return registros
