"""Teste do Monte Carlo dos cenários, sem precisar do backend.

Rodar:  .venv/bin/python teste_monte_carlo.py   (imprime "ok" se tudo passar)
"""

import pandas as pd

import monte_carlo

ATUAL = pd.Period("2026-11", freq="M")

clientes = [
    {"id": 1, "segmento": "Indústria", "nivel": "A"},  # ativo 10.000
    {"id": 2, "segmento": "Indústria", "nivel": "B"},  # ativo 4.000 + pendente 3.000
    {"id": 3, "segmento": "Comércio", "nivel": "B"},   # sem contrato
    {"id": 4, "segmento": "Comércio", "nivel": "C"},   # ativo 1.000
    {"id": 5, "segmento": "Comércio", "nivel": "C"},   # sem contrato
]
contratos = [
    {"clienteId": 1, "valor": 10000, "status": 1},
    {"clienteId": 2, "valor": 4000, "status": 1},
    {"clienteId": 2, "valor": 3000, "status": 0},
    {"clienteId": 4, "valor": 1000, "status": 1},
]
# Previsão base: receita parada em 15.000, com faixa de ±1.282 (desvio de 1.000 por mês).
previsoes = [{"recorte": "carteira", "chave": "", "metrica": "receita_ativa", "metodo": "holt", "principal": True,
              "mes": str(ATUAL + h), "valor": 15000.0, "inferior": 15000 - 1281.6, "superior": 15000 + 1281.6}
             for h in range(1, 7)]
series = [{"recorte": "carteira", "chave": "", "metrica": "receita_ativa", "pontos": [{"mes": "2026-11", "valor": 15000.0}]}]

base = monte_carlo.preparar(clientes, contratos, previsoes, series, "", ATUAL)
assert base["quantos"] == {"A": 1, "B": 2, "C": 2}
assert base["media_nivel"] == {"A": 10000.0, "B": 2000.0, "C": 500.0}
assert base["ticket"] == 5000.0 and base["sem_contrato"] == 2
assert base["metodo"] == "Holt" and base["meses"][0] == "2026-12"
assert abs(base["desvio"][0] - 1000) < 1e-6

# 1. Sem premissas e sem incerteza do modelo: todas as simulações iguais à base.
sem_incerteza = {**base, "desvio": base["desvio"] * 0}
r = monte_carlo.simular(sem_incerteza, {}, meta=15000)
assert r["p10"] == r["p50"] == r["p90"] == [15000.0] * 6, r["p50"]
assert r["chanceMeta"] == 1.0 and r["chanceAcimaDeHoje"] == 0.0

# 2. Perder TODOS os contratos (chance 100%): no último mês todos já foram perdidos -> 15.000 - 15.000 = 0.
r = monte_carlo.simular(sem_incerteza, {"perda": 1.0})
assert r["p90"][-1] == 0.0, r["p90"]
assert r["p50"][0] > r["p50"][-1]  # as perdas se acumulam mês a mês (cada uma num mês sorteado)

# 3. Fechar todos os pendentes: +3.000 no fim do período, em todas as simulações.
r = monte_carlo.simular(sem_incerteza, {"pendentes": 1.0})
assert r["p10"][-1] == r["p90"][-1] == 18000.0

# 4. Só a incerteza do modelo: mediana perto da base, faixa de 80% ≈ ±1.282 (um desvio de 1.000 × 1,28).
r = monte_carlo.simular(base, {})
assert abs(r["p50"][-1] - 15000) < 100, r["p50"][-1]
assert abs((r["p90"][-1] - r["p10"][-1]) / 2 - 1281.6) < 120, (r["p10"][-1], r["p90"][-1])
assert abs(r["chanceAcimaDeHoje"] - 0.5) < 0.05

# 5. Chance da meta: metade dos clientes sem contrato fecha (2 × 50%, +5.000 cada) -> meta de 20.000
#    (precisa de pelo menos 1 dos 2) é atingida em ~75% das simulações no fim do período.
r = monte_carlo.simular(sem_incerteza, {"ativar": 0.5}, meta=20000)
assert abs(r["chanceMeta"] - 0.75) < 0.04, r["chanceMeta"]
assert r["chanceMetaPorMes"] == sorted(r["chanceMetaPorMes"])  # a chance só cresce com o tempo

# 6. Mesma semente = mesmo resultado; percentis sempre em ordem.
a = monte_carlo.simular(base, {"cParaB": 0.3, "perda": 0.1}, meta=16000)
b = monte_carlo.simular(base, {"cParaB": 0.3, "perda": 0.1}, meta=16000)
assert a == b
assert all(x <= y <= z for x, y, z in zip(a["p10"], a["p50"], a["p90"]))

# 7. Recorte por segmento e sem previsão: base parada na receita do segmento, sem incerteza do modelo.
seg = monte_carlo.preparar(clientes, contratos, [], [], "Comércio", ATUAL)
assert seg["atual"] == 1000.0 and list(seg["base"]) == [1000.0] * 6 and seg["metodo"] is None
assert seg["meses"] == ["2026-12", "2027-01", "2027-02", "2027-03", "2027-04", "2027-05"]

print("ok")
