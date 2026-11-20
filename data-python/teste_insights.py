"""Teste das regras de insights, sem precisar do backend.

Rodar:  .venv/bin/python teste_insights.py   (imprime "ok" se tudo passar)
"""

from datetime import date

import insights

HOJE = date(2026, 11, 16)

clientes = [
    {"id": 1, "nome": "A", "segmento": "Indústria", "nivel": "A", "faturamento": 150000},
    {"id": 2, "nome": "B", "segmento": "Indústria", "nivel": "B", "faturamento": 175000},
    {"id": 3, "nome": "C", "segmento": "Indústria", "nivel": "C", "faturamento": 210000},
    {"id": 4, "nome": "D", "segmento": "Indústria", "nivel": "A", "faturamento": 420000},  # fora do padrão
    {"id": 5, "nome": "E", "segmento": "Serviços", "nivel": "A", "faturamento": 64000},    # A sem contrato ativo
    {"id": 6, "nome": "F", "segmento": "Serviços", "nivel": "C", "faturamento": None},     # sem faturamento
]
contratos = [
    {"id": 10, "clienteId": 1, "dataInicio": "2026-05-20", "valor": 12000, "status": 1},
    {"id": 11, "clienteId": 2, "dataInicio": "2026-10-01", "valor": 9000, "status": 0},  # pendente há 46 dias
    {"id": 12, "clienteId": 4, "dataInicio": "2026-11-06", "valor": 15000, "status": 0},  # pendente há 10 dias
    {"id": 13, "clienteId": 4, "dataInicio": "2026-09-01", "valor": 38000, "status": 1},
    {"id": 14, "clienteId": 3, "dataInicio": "2026-01-01", "valor": 8000, "status": 1},
    {"id": 15, "clienteId": 5, "dataInicio": "2025-01-01", "valor": 6000, "status": 2},
]

resultado = insights.gerar(clientes, contratos, HOJE)
pares = {(i["tipo"], i["clienteId"]) for i in resultado}

assert ("anomalia", 4) in pares, "faturamento de 420 mil deveria ser fora do padrão da indústria"
assert ("risco", 2) in pares, "contrato pendente há 46 dias deveria virar risco"
assert ("risco", 4) not in pares, "contrato pendente há 10 dias ainda não é risco"
assert ("risco", 5) in pares, "nível A sem contrato ativo deveria virar risco"
assert ("risco", 1) not in pares, "nível A com contrato ativo não é risco"
assert ("oportunidade", 3) in pares, "nível C entre os maiores faturamentos deveria ser oportunidade"
por_cliente = [i for i in resultado if i["clienteId"] is not None]
assert len(por_cliente) == 4, f"esperava 4 insights por cliente, vieram {len(por_cliente)}: {por_cliente}"
# Regra nova de concentração: os 2 maiores (20% de 6 clientes, arredondado para cima) somam 86% da receita.
carteira = [i for i in resultado if i["clienteId"] is None]
assert len(carteira) == 1 and "86%" in carteira[0]["descricao"], carteira

# Segmento com poucos clientes não gera anomalia.
assert not [i for i in resultado if i["tipo"] == "anomalia" and i["clienteId"] in (5, 6)]

# Planilha só com FAIXAS (sem número exato): as regras usam a referência da faixa (faixaOrdem) e citam a faixa.
so_faixas = [
    {"id": 1, "segmento": "Indústria", "nivel": "A", "faixaFaturamento": "360 mil a 4,8 milhões", "faixaOrdem": 2_580_000},
    {"id": 2, "segmento": "Indústria", "nivel": "B", "faixaFaturamento": "360 mil a 4,8 milhões", "faixaOrdem": 2_580_000},
    {"id": 3, "segmento": "Indústria", "nivel": "B", "faixaFaturamento": "360 mil a 4,8 milhões", "faixaOrdem": 2_580_000},
    {"id": 4, "segmento": "Indústria", "nivel": "C", "faixaFaturamento": "4,8 a 30 milhões", "faixaOrdem": 17_400_000},
    {"id": 5, "segmento": "Indústria", "nivel": "A", "faixaFaturamento": "Acima de 30 milhões", "faixaOrdem": 45_000_000},
]
r2 = insights.gerar(so_faixas, [], HOJE)
anomalias = [i for i in r2 if i["tipo"] == "anomalia"]
assert [i["clienteId"] for i in anomalias] == [5], r2
assert "Acima de 30 milhões" in anomalias[0]["descricao"]
assert ("oportunidade", 4) in {(i["tipo"], i["clienteId"]) for i in r2}


# ---------- regras novas ----------
from datetime import date as _d

def tipos_de(lista, cliente=None):
    return [(i["tipo"], i["clienteId"]) for i in lista if cliente is None or i["clienteId"] == cliente]

# Venda cruzada: 4 clientes de Indústria B; 3 têm Firewall e o cliente 13 não (3 de 3 pares = 100%).
cli = [{"id": n, "segmento": "Indústria", "nivel": "B", "consultor": {"nome": "Ana"}} for n in (10, 11, 12, 13)]
srv = [{"clienteId": n, "categoria": "Firewall", "nome": "Firewall gerenciado"} for n in (10, 11, 12)]
srv += [{"clienteId": n, "categoria": "Link", "nome": "Link dedicado"} for n in (10, 11, 12, 13)]
r = insights.gerar(cli, [], HOJE, servicos=srv)
assert tipos_de(r) == [("oportunidade", 13)], r
assert "3 de 3 clientes de Indústria nível B têm Firewall gerenciado" in r[0]["descricao"], r[0]["descricao"]

# Ticket incoerente e dependência de consultor.
cli = [
    {"id": 1, "segmento": "S", "nivel": "A", "consultor": {"nome": "Ana"}},    # paga 1.000: abaixo da média B
    {"id": 2, "segmento": "S", "nivel": "A", "consultor": {"nome": "Ana"}},    # paga 20.000
    {"id": 3, "segmento": "S", "nivel": "B", "consultor": {"nome": "Carla"}},  # paga 5.000 (Bruno fica com 33%)
    {"id": 4, "segmento": "S", "nivel": "C", "consultor": {"nome": "Bruno"}},  # paga 15.000: acima da média A (10.500)
    {"id": 5, "segmento": "S", "nivel": "B", "consultor": {"nome": "Carla"}},  # paga 5.000
]
ctr = [{"id": 100 + n, "clienteId": n, "dataInicio": "2026-01-01", "valor": v, "status": 1}
       for n, v in [(1, 1000), (2, 20000), (3, 5000), (4, 15000), (5, 5000)]]
r = insights.gerar(cli, ctr, HOJE)
assert ("risco", 1) in tipos_de(r) and ("oportunidade", 4) in tipos_de(r), r
dependencia = [i for i in r if i["descricao"].startswith("Dependência")]
assert len(dependencia) == 1 and "Ana concentra 46%" in dependencia[0]["descricao"], dependencia  # 21.000 / 46.000

# Carteira parada: só quem tem login; Ana enviou há 40 dias, Bruno nunca, Carla não tem acesso.
cons = [
    {"nome": "Ana", "login": "ana@x", "ultimoEnvio": "2026-10-07T10:00:00"},
    {"nome": "Bruno", "login": "bruno@x", "ultimoEnvio": None},
    {"nome": "Carla", "login": None, "ultimoEnvio": None},
    {"nome": "Diego", "login": "diego@x", "ultimoEnvio": "2026-11-10T10:00:00"},
]
r = insights.carteira_parada(cons, HOJE)
assert [i["descricao"].split()[0] for i in r] == ["Ana", "Bruno"], r
assert "há 40 dias" in r[0]["descricao"]

# Tendência: receita de Comércio caiu de ~100 para ~70 (−30%); novos contratos estáveis não geram sinal.
def serie(recorte, chave, metrica, valores):
    meses = [str(_pd.Period("2026-11", freq="M") - (len(valores) - 1 - i)) for i in range(len(valores))]
    return {"recorte": recorte, "chave": chave, "metrica": metrica,
            "pontos": [{"mes": m, "valor": v} for m, v in zip(meses, valores)]}

import pandas as _pd
series = [
    serie("segmento", "Comércio", "receita_ativa", [100, 100, 100, 70, 70, 70]),
    serie("carteira", "", "novos_contratos", [3, 3, 3, 3, 3, 3, 3, 0]),  # novembro (incompleto) fica de fora
]
r = insights.tendencias(series, _pd.Period("2026-11", freq="M"))
assert len(r) == 1 and r[0]["tipo"] == "risco" and "receita mensal de Comércio caiu 30%" in r[0]["descricao"], r

# Sinal de previsão: receita prevista 20% acima da média dos últimos 3 meses (80, 100, 120 -> 100).
prev = [{"recorte": "carteira", "chave": "", "metrica": "receita_ativa", "metodo": "linear", "principal": True,
         "erro": 3.2, "mes": "2027-05", "valor": 120.0}]
receita = [serie("carteira", "", "receita_ativa", [90, 80, 100, 120])]
r = insights.sinais_de_previsao(prev, receita, _pd.Period("2026-11", freq="M"))
assert len(r) == 1 and r[0]["tipo"] == "oportunidade", r
assert r[0]["descricao"] == "Previsão: a receita mensal ativa sobe 20% até maio/2027 (Regressão linear, erro de 3% no teste).", r[0]["descricao"]
# A mesma previsão vinda de um método que errou 35% no teste não vira alerta.
assert insights.sinais_de_previsao([{**prev[0], "erro": 35.0}], receita, _pd.Period("2026-11", freq="M")) == []

print("ok")
