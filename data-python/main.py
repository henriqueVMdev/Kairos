"""Pipeline de análise do Kairós: sinais (insights) e previsões.

Como rodar (com o backend ligado):
    cd data-python
    .venv/bin/python main.py          (Windows: .venv\\Scripts\\python main.py)
O backend também roda este arquivo sozinho: no botão "Recalcular sinais" e depois de cada envio de planilha.

Subcomando monte-carlo (tela de Cenários, botão "Simular incerteza"):
    .venv/bin/python main.py monte-carlo  < premissas.json
lê as premissas em JSON do stdin e escreve o resultado em JSON numa linha só (ver monte_carlo.py).

O que faz:
    1. busca na API os clientes, contratos, serviços, consultores e o histórico mensal da carteira;
    2. calcula as previsões de 6 meses (previsao.py) e grava;
    3. roda as regras de insights.py (inclusive os sinais que nascem das previsões) e grava.
As previsões vêm antes porque alguns sinais dependem delas ("Previsão: receita sobe 12%...").
"""

import json
import sys
from collections import Counter

import api
import insights
import monte_carlo
import previsao


def main():
    print("Buscando dados na API...")
    clientes = api.buscar_clientes()
    contratos = api.buscar_contratos()
    servicos = api.buscar_servicos()
    consultores = api.buscar_consultores()
    series = api.buscar_series()
    print(f"  {len(clientes)} clientes, {len(contratos)} contratos, {len(servicos)} serviços, {len(series)} séries")

    previsoes = previsao.gerar(series)
    principais = {(p["recorte"], p["chave"], p["metrica"]): p["metodo"] for p in previsoes if p["principal"]}
    print(f"Previsões: {len(principais)} séries, métodos escolhidos {dict(Counter(principais.values()))}")
    print(f"Gravadas na API: {api.gravar_previsoes(previsoes)}")

    novos = insights.gerar(clientes, contratos, servicos=servicos, series=series,
                           consultores=consultores, previsoes=previsoes)
    # Counter conta quantas vezes cada tipo aparece: {"risco": 2, "anomalia": 1}
    print(f"Insights gerados: {len(novos)} {dict(Counter(i['tipo'] for i in novos))}")
    print(f"Gravados na API: {api.gravar_insights(novos)}")


# Só roda main() quando o arquivo é executado direto (python main.py),
# não quando outro arquivo faz "import main".
if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "monte-carlo":
        # json.load(sys.stdin): lê o JSON que o backend escreveu na entrada do processo.
        print(json.dumps(monte_carlo.via_api(json.load(sys.stdin))))
    else:
        main()
