"""Configuração do serviço Python, lida das variáveis de ambiente (python-dotenv).

Ordem de prioridade de cada variável:
  1. variável de ambiente do sistema (é assim no servidor: Azure, AWS);
  2. arquivo data-python/.env;
  3. arquivo backend/.env (para não repetir o banco e a chave do serviço em dois lugares);
  4. o padrão escrito aqui.
"""

import os
from pathlib import Path

from dotenv import load_dotenv

PASTA = Path(__file__).parent

# override=False: o que já está definido NÃO é sobrescrito. Por isso a ordem das chamadas é a prioridade.
load_dotenv(PASTA / ".env", override=False)
load_dotenv(PASTA.parent / "backend" / ".env", override=False)

# Banco: as MESMAS variáveis do backend. DB_URL pode vir no formato do Java (jdbc:postgresql://...);
# o banco.py converte para o formato do SQLAlchemy. O padrão é o PostgreSQL do compose.yaml.
DB_URL = os.environ.get("DB_URL", "jdbc:postgresql://localhost:5432/kairos")
DB_USER = os.environ.get("DB_USER", "kairos")
DB_PASSWORD = os.environ.get("DB_PASSWORD", "kairos")

# Chave que o backend manda no cabeçalho X-Chave-Servico. Sem ela, o serviço recusa tudo (menos /health e a
# documentação): só o backend, que valida login e permissão, pode mandar o Python gravar.
CHAVE_SERVICO = os.environ.get("KAIROS_PYTHON_CHAVE", "")

# Dados de demonstração (clientes, contratos e 27 meses de histórico). Desligado por padrão: o painel começa vazio
# e só se enche com a planilha enviada. Com "false", a subida também REMOVE do banco os dados de exemplo que sobraram
# (só o que está marcado como exemplo). Ligue com KAIROS_DADOS_EXEMPLO=true para uma demonstração.
DADOS_EXEMPLO = os.environ.get("KAIROS_DADOS_EXEMPLO", "false").lower() == "true"

# Histórico de demonstração da carteira (27 meses para trás, marcado como exemplo). A planilha não traz datas e a
# carteira só acumula uma fotografia por dia, então sem isto os gráficos de linha e as previsões ficam com um ponto só.
# É montado de trás para frente a partir da carteira de hoje (exemplos.popular_historico) e o Painel avisa
# "até tal mês, o histórico é de demonstração". Os meses reais, a partir do primeiro envio, valem mais que os de demonstração.
# "false" desliga e apaga o histórico de demonstração.
HISTORICO_DEMO = os.environ.get("KAIROS_HISTORICO_DEMO", "true").lower() == "true"

# Porta do serviço (python api.py). O backend chama http://localhost:8000 por padrão (KAIROS_PYTHON_URL).
PORTA = int(os.environ.get("PORT", "8000"))

# Endereço em que o serviço escuta. 127.0.0.1 = só a própria máquina (o backend roda ao lado).
# Na nuvem, com backend e Python em servidores diferentes: HOST=0.0.0.0 (e a chave protege as rotas).
HOST = os.environ.get("HOST", "127.0.0.1")
