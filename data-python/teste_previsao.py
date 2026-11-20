"""Teste das previsões, sem precisar do backend.

Rodar:  .venv/bin/python teste_previsao.py   (imprime "ok" se tudo passar)
"""

import numpy as np
import pandas as pd

import previsao

ATUAL = pd.Period("2026-11", freq="M")


def serie(metrica, valores, recorte="carteira", chave=""):
    meses = [ATUAL - (len(valores) - 1 - i) for i in range(len(valores))]
    return {"recorte": recorte, "chave": chave, "metrica": metrica,
            "pontos": [{"mes": str(m), "valor": float(v)} for m, v in zip(meses, valores)]}


def por_metodo(registros):
    resultado = {}
    for r in registros:
        resultado.setdefault(r["metodo"], []).append(r)
    return resultado


# 1. Reta perfeita (8 meses): a regressão acerta tudo, é a principal e prevê a continuação exata.
r = por_metodo(previsao.prever_serie(serie("clientes_ativos", [10 + 2 * i for i in range(8)]), ATUAL))
assert set(r) == {"linear", "holt"}, r.keys()                 # 5 meses de treino: Holt entra, Holt-Winters não
assert r["linear"][0]["principal"] and r["linear"][0]["erro"] == 0.0
assert [p["valor"] for p in r["linear"]] == [26, 28, 30, 32, 34, 36]
assert [p["mes"] for p in r["linear"]] == ["2026-12", "2027-01", "2027-02", "2027-03", "2027-04", "2027-05"]
assert sum(p["principal"] for registros in r.values() for p in registros) == 6  # 1 método × 6 meses

# 2. Histórico curto (5 meses) ou série toda zerada: nenhuma previsão.
assert previsao.prever_serie(serie("clientes_ativos", [1, 2, 3, 4, 5]), ATUAL) == []
assert previsao.prever_serie(serie("receita_ativa", [0] * 12), ATUAL) == []

# 3. Sazonalidade forte: 28 meses terminando em fevereiro, com dezembro e janeiro 40% mais fracos.
#    Os 3 meses de teste (dez, jan, fev) incluem a baixa: só o Holt-Winters, que aprende o padrão
#    de cada mês, acerta. Ele vence o teste e vira o principal.
fev = pd.Period("2027-02", freq="M")
rng = np.random.default_rng(7)
sazonal = {"recorte": "carteira", "chave": "", "metrica": "receita_ativa", "pontos": [
    {"mes": str(m), "valor": float(1000 * (0.6 if m.month in (12, 1) else 1.0) * (1 + rng.normal(0, 0.01)))}
    for m in pd.period_range(fev - 27, fev, freq="M")
]}
r = por_metodo(previsao.prever_serie(sazonal, fev))
assert set(r) == {"linear", "holt", "holt_winters"}, r.keys()
assert r["holt_winters"][0]["principal"], {m: v[0]["erro"] for m, v in r.items()}
assert r["holt_winters"][0]["erro"] < r["linear"][0]["erro"]
# O horizonte (março a agosto) só tem meses normais: a previsão fica perto de 1000.
assert all(900 < p["valor"] < 1100 for p in r["holt_winters"]), [p["valor"] for p in r["holt_winters"]]

# 4. Faixa de incerteza: contém o valor e alarga com a distância.
for registros in r.values():
    larguras = [p["superior"] - p["inferior"] for p in registros]
    assert all(p["inferior"] <= p["valor"] <= p["superior"] for p in registros)
    assert larguras == sorted(larguras), larguras

# 5. Novos contratos: o mês atual (incompleto) fica fora do histórico.
r = previsao.prever_serie(serie("novos_contratos", [4, 4, 4, 4, 4, 4, 4, 0]), ATUAL)
assert r and r[0]["mes"] == "2026-11", r[0]["mes"]            # a previsão começa NO mês atual
assert all(abs(p["valor"] - 4) < 1e-6 for p in r if p["metodo"] == "linear")

# 6. Só as séries combinadas ganham previsão.
todas = [serie("receita_ativa", [1] * 8), serie("clientes", [1] * 8), serie("receita_ativa", [1] * 8, "nivel", "A"),
         serie("receita_ativa", [1] * 8, "segmento", "Comércio")]
assert [(s["recorte"], s["metrica"]) for s in previsao.series_previstas(todas)] == [
    ("carteira", "receita_ativa"), ("segmento", "receita_ativa")]

print("ok")
