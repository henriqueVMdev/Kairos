"""Pipeline de insights do Kairos.

Como rodar (com o backend ligado):
    cd data-python
    .venv/bin/python main.py          (Windows: .venv\\Scripts\\python main.py)

O que faz:
    1. busca clientes e contratos na API do backend;
    2. roda as regras de insights.py;
    3. envia os insights para a API, que substitui os antigos.
Depois disso, o bloco "Insights" do /painel mostra o resultado.
"""

from collections import Counter

import api
import insights


def main():
    print("Buscando dados na API...")
    clientes = api.buscar_clientes()
    contratos = api.buscar_contratos()
    print(f"  {len(clientes)} clientes, {len(contratos)} contratos")

    novos = insights.gerar(clientes, contratos)

    # Counter conta quantas vezes cada tipo aparece: {"risco": 2, "anomalia": 1}
    por_tipo = Counter(i["tipo"] for i in novos)
    print(f"Insights gerados: {len(novos)} {dict(por_tipo)}")

    gravados = api.gravar_insights(novos)
    print(f"Gravados na API: {gravados}")


# Só roda main() quando o arquivo é executado direto (python main.py),
# não quando outro arquivo faz "import main".
if __name__ == "__main__":
    main()
