"""Monte Carlo dos cenários: 2.000 futuros possíveis para os próximos 6 meses.

Chamado pelo backend (POST /api/cenarios/monte-carlo), que repassa para a rota do Python
POST /cenarios/monte-carlo (api.py). Nada é gravado: a resposta volta direto para a tela de Cenários.

A ideia: a simulação da tela mostra UM futuro ("se 10% dos clientes C subirem..."). Mas 10% é uma
chance, não uma certeza: pode subir 1 cliente, pode subir 3, pode ser em janeiro ou em maio. O Monte
Carlo sorteia isso milhares de vezes e mostra o leque de resultados possíveis.

Em cada uma das SIMULACOES rodadas, três coisas são sorteadas:
  1. cada evento das premissas acontece ou não, com a chance escolhida na tela
     (cada cliente C sobe com 10% de chance, cada pendente fecha com 50%...);
  2. o mês em que cada evento acontece (de 1 a 6, todos com a mesma chance);
  3. o erro da previsão base: o modelo errou para cima ou para baixo, do tamanho dos erros dele no passado.
Resultado: para cada mês, os percentis 10, 50 e 90 (80% das simulações caem entre o 10 e o 90)
e a chance de atingir a meta.

Semente fixa: as mesmas premissas dão sempre o mesmo resultado (bom para apresentar e para testar).
"""

import numpy as np
import pandas as pd

import previsao

SIMULACOES = 2000
SEMENTE = 42
MESES = previsao.HORIZONTE  # 6
ATIVO, PENDENTE = 1, 0


def preparar(clientes: list, contratos: list, previsoes: list, series: list, segmento: str,
             mes_atual: pd.Period | None = None) -> dict:
    """A carteira de hoje (do segmento escolhido) no formato que a simulação usa.

    Mesma conta da tela (frontend/src/lib/cenarios.js): valor médio por cliente de cada nível,
    ticket médio dos contratos ativos, pendentes e ativos de cada cliente.
    """
    mes_atual = mes_atual or pd.Period(pd.Timestamp.today(), freq="M")
    escolhidos = [c for c in clientes if not segmento or c.get("segmento") == segmento]
    ids = {c["id"] for c in escolhidos}
    do_recorte = [ct for ct in contratos if ct.get("clienteId") in ids]
    ativos = np.array([ct["valor"] for ct in do_recorte if ct["status"] == ATIVO], dtype=float)
    pendentes = np.array([ct["valor"] for ct in do_recorte if ct["status"] == PENDENTE], dtype=float)

    receita_cliente = {}
    for ct in do_recorte:
        if ct["status"] == ATIVO:
            receita_cliente[ct["clienteId"]] = receita_cliente.get(ct["clienteId"], 0) + ct["valor"]
    media_nivel = {}
    quantos = {}
    for nivel in ("A", "B", "C"):
        do_nivel = [c for c in escolhidos if c.get("nivel") == nivel]
        quantos[nivel] = len(do_nivel)
        media_nivel[nivel] = sum(receita_cliente.get(c["id"], 0) for c in do_nivel) / len(do_nivel) if do_nivel else 0.0

    # Previsão base: a principal da receita do recorte (calculada por previsao.py).
    recorte, chave = ("segmento", segmento) if segmento else ("carteira", "")
    principal = sorted((p for p in previsoes if p["principal"] and p["recorte"] == recorte
                        and p["chave"] == chave and p["metrica"] == "receita_ativa"), key=lambda p: p["mes"])
    serie = next((s for s in series if s["recorte"] == recorte and s["chave"] == chave
                  and s["metrica"] == "receita_ativa"), None)
    atual = serie["pontos"][-1]["valor"] if serie and serie["pontos"] else float(ativos.sum())

    if principal:
        meses = [p["mes"] for p in principal][:MESES]
        base = np.array([p["valor"] for p in principal][:MESES], dtype=float)
        # A previsão guarda a faixa de 80% (valor ± 1,28 desvios); daqui sai o desvio de cada mês.
        desvio = np.array([(p["superior"] - p["valor"]) / previsao.Z_80 for p in principal][:MESES], dtype=float)
        metodo = previsao.NOMES.get(principal[0]["metodo"], principal[0]["metodo"])
    else:
        # Sem previsão (histórico curto): a base é a receita de hoje parada, sem incerteza do modelo.
        meses = [str(mes_atual + h) for h in range(1, MESES + 1)]
        base = np.full(MESES, atual, dtype=float)
        desvio = np.zeros(MESES)
        metodo = None

    return {
        "meses": meses, "atual": float(atual), "base": base, "desvio": desvio, "metodo": metodo,
        "ativos": ativos, "pendentes": pendentes, "quantos": quantos, "media_nivel": media_nivel,
        "ticket": float(ativos.mean()) if len(ativos) else 0.0,
        "sem_contrato": sum(1 for c in escolhidos if c["id"] not in receita_cliente),
    }


def simular(base: dict, premissas: dict, meta: float | None = None,
            simulacoes: int = SIMULACOES, semente: int = SEMENTE) -> dict:
    """As simulações em si. Conta pura (sem banco): testada em teste_monte_carlo.py."""
    gerador = np.random.default_rng(semente)
    p = {"cParaB": 0.0, "bParaA": 0.0, "pendentes": 0.0, "ativar": 0.0, "perda": 0.0, **premissas}
    media = base["media_nivel"]
    # efeito[s, h] = quanto as premissas mudaram a receita na simulação s, no mês h (acumulado).
    efeito = np.zeros((simulacoes, MESES))

    def eventos(valores: np.ndarray, chance: float):
        """Cada item (cliente ou contrato) acontece com a chance dada, num mês sorteado.

        valores = quanto cada item muda a receita mensal quando acontece (negativo = perda).
        A partir do mês do evento, o efeito fica valendo nos meses seguintes.
        """
        if len(valores) == 0 or chance <= 0:
            return
        # Matrizes simulações × itens: uma linha por simulação, uma coluna por cliente/contrato.
        acontece = gerador.random((simulacoes, len(valores))) < chance
        mes = gerador.integers(0, MESES, (simulacoes, len(valores)))  # 0 = primeiro mês previsto
        for h in range(MESES):
            efeito[:, h] += ((acontece & (mes <= h)) * valores).sum(axis=1)

    eventos(np.full(base["quantos"]["C"], media["B"] - media["C"]), p["cParaB"])
    eventos(np.full(base["quantos"]["B"], media["A"] - media["B"]), p["bParaA"])
    eventos(base["pendentes"], p["pendentes"])
    eventos(np.full(base["sem_contrato"], base["ticket"]), p["ativar"])
    eventos(-base["ativos"], p["perda"])

    # Erro da previsão base: UM sorteio por simulação, que vale para os 6 meses daquela simulação
    # (se o modelo erra para cima em janeiro, tende a errar para cima em fevereiro também).
    erro_modelo = gerador.standard_normal((simulacoes, 1)) * base["desvio"]
    receita = np.clip(base["base"] + erro_modelo + efeito, 0, None)

    p10, p50, p90 = np.percentile(receita, [10, 50, 90], axis=0)
    final = receita[:, -1]
    redondo = lambda xs: [round(float(x), 2) for x in xs]
    return {
        "meses": base["meses"],
        "atual": round(base["atual"], 2),
        "metodo": base["metodo"],
        "simulacoes": simulacoes,
        "base": redondo(base["base"]),
        "p10": redondo(p10), "p50": redondo(p50), "p90": redondo(p90),
        "media": redondo(receita.mean(axis=0)),
        "chanceAcimaDeHoje": round(float((final > base["atual"]).mean()), 4),
        "meta": meta,
        "chanceMeta": None if meta is None else round(float((final >= meta).mean()), 4),
        "chanceMetaPorMes": None if meta is None else [round(float((receita[:, h] >= meta).mean()), 4) for h in range(MESES)],
    }


def via_banco(entrada: dict) -> dict:
    """Lê a carteira no banco e simula. entrada = {"premissas": {...}, "segmento": "", "meta": None}."""
    import fotografia  # aqui dentro: os testes usam preparar/simular sem precisar do banco
    import main

    segmento = entrada.get("segmento") or ""
    base = preparar(main.carregar_clientes(), main.carregar_contratos(), main.carregar_previsoes(),
                    fotografia.series_mensais(), segmento)
    return simular(base, entrada.get("premissas") or {}, entrada.get("meta"))
