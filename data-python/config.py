"""Configuração do pipeline: de onde vem a URL da API e como ele faz login.

Ordem de prioridade:
  1. variável de ambiente API_URL (ex.: API_URL=http://... python main.py)
  2. arquivo data-python/.env  (copie o .env.example)
  3. padrão: http://localhost:8080/api
"""

import os
from pathlib import Path

PASTA = Path(__file__).parent


def _ler_env(caminho: Path) -> dict:
    """Lê um arquivo .env simples (CHAVE=valor por linha) e devolve um dicionário.

    Linhas vazias e linhas começando com # são ignoradas.
    Feito à mão para não precisar instalar a biblioteca python-dotenv.
    """
    valores = {}
    if not caminho.exists():
        return valores
    for linha in caminho.read_text(encoding="utf-8").splitlines():
        linha = linha.strip()
        if not linha or linha.startswith("#") or "=" not in linha:
            continue
        chave, valor = linha.split("=", 1)  # 1 = divide só no primeiro "="
        valores[chave.strip()] = valor.strip()
    return valores


_env = _ler_env(PASTA / ".env")

# rstrip("/") tira a barra do final, para "…/api/" e "…/api" funcionarem igual.
API_URL = os.environ.get("API_URL", _env.get("API_URL", "http://localhost:8080/api")).rstrip("/")

# Login do pipeline. A API exige token desde que o JWT ficou pronto.
#  - Pelo botão "Recalcular sinais": o backend já passa o token de quem clicou em KAIROS_TOKEN.
#  - Rodando à mão (python main.py): faz login com API_EMAIL e API_SENHA do .env.
# KAIROS_TOKEN só vem da variável de ambiente, nunca do .env: o token vence em 8 horas.
TOKEN = os.environ.get("KAIROS_TOKEN")
API_EMAIL = os.environ.get("API_EMAIL", _env.get("API_EMAIL", ""))
API_SENHA = os.environ.get("API_SENHA", _env.get("API_SENHA", ""))
