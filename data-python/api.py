"""Conversa com a API do backend (Spring Boot) usando só a biblioteca padrão do Python.

O pipeline NÃO acessa o banco direto: lê e grava pela API.
Assim só o backend conhece o banco, e trocar H2 por PostgreSQL não muda nada aqui.
"""

import json
import urllib.error
import urllib.request

from config import API_URL


def _requisicao(metodo: str, caminho: str, corpo=None):
    """Faz uma requisição HTTP e devolve o JSON da resposta já convertido para Python.

    corpo: qualquer coisa que vire JSON (lista, dicionário). None = sem corpo.
    """
    dados = None if corpo is None else json.dumps(corpo).encode("utf-8")
    requisicao = urllib.request.Request(
        API_URL + caminho,
        data=dados,
        method=metodo,
        headers={"Content-Type": "application/json", "Accept": "application/json"},
    )
    try:
        # "with" fecha a conexão sozinho no final, mesmo se der erro.
        with urllib.request.urlopen(requisicao, timeout=30) as resposta:
            return json.loads(resposta.read().decode("utf-8"))
    except urllib.error.HTTPError as erro:
        # A API respondeu, mas com erro (400, 404, 500...). Mostra a mensagem que o backend mandou.
        detalhe = erro.read().decode("utf-8", errors="replace")
        raise SystemExit(f"A API respondeu {erro.code} em {metodo} {caminho}: {detalhe}")
    except urllib.error.URLError as erro:
        # Nem conseguiu conectar: o backend provavelmente não está rodando.
        raise SystemExit(f"Não consegui conectar em {API_URL}. O backend está rodando? ({erro.reason})")


def buscar_clientes() -> list:
    return _requisicao("GET", "/clientes")


def buscar_contratos() -> list:
    return _requisicao("GET", "/contratos")


def gravar_insights(insights: list) -> int:
    """Envia a lista nova de insights. O backend apaga os antigos e grava estes."""
    resposta = _requisicao("POST", "/insights/lote", insights)
    return resposta["gravados"]
