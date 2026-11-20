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
assert len(resultado) == 4, f"esperava 4 insights, vieram {len(resultado)}: {resultado}"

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

print("ok")
