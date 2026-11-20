"""Conversa com a API do backend (Spring Boot) usando só a biblioteca padrão do Python.

O pipeline NÃO acessa o banco direto: lê e grava pela API.
Assim só o backend conhece o banco, e trocar H2 por PostgreSQL não muda nada aqui.
"""

import json
import urllib.error
import urllib.request

import config
from config import API_URL


_token = config.TOKEN  # None até o primeiro login, se o backend não passou um


def _token_de_acesso() -> str:
    """Devolve o token JWT, fazendo login uma única vez se ainda não houver um."""
    global _token  # global: altera a variável do módulo, não cria uma local
    if _token is None:
        if not (config.API_EMAIL and config.API_SENHA):
            raise SystemExit("A API exige login: preencha API_EMAIL e API_SENHA no data-python/.env "
                             "(ou rode pelo botão Recalcular sinais).")
        resposta = _requisicao("POST", "/auth/login",
                               {"email": config.API_EMAIL, "senha": config.API_SENHA}, autenticar=False)
        _token = resposta["token"]
    return _token


def _requisicao(metodo: str, caminho: str, corpo=None, autenticar: bool = True):
    """Faz uma requisição HTTP e devolve o JSON da resposta já convertido para Python.

    corpo: qualquer coisa que vire JSON (lista, dicionário). None = sem corpo.
    autenticar: manda o token no cabeçalho Authorization. Só o próprio login vai sem.
    """
    dados = None if corpo is None else json.dumps(corpo).encode("utf-8")
    cabecalhos = {"Content-Type": "application/json", "Accept": "application/json"}
    if autenticar:
        cabecalhos["Authorization"] = "Bearer " + _token_de_acesso()
    requisicao = urllib.request.Request(
        API_URL + caminho,
        data=dados,
        method=metodo,
        headers=cabecalhos,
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


def buscar_resumo_clientes() -> list:
    """Resumo de cada cliente: segmento, nível e receita mensal (Monte Carlo dos cenários)."""
    return _requisicao("GET", "/clientes/resumo")


def buscar_previsoes() -> list:
    """As previsões do último recálculo (a base do Monte Carlo)."""
    return _requisicao("GET", "/previsoes")


def buscar_servicos() -> list:
    """[{clienteId, categoria, nome}]: os serviços de cada cliente (regra de venda cruzada)."""
    return _requisicao("GET", "/servicos/por-cliente")


def buscar_consultores() -> list:
    """Resumo de cada consultor: login e último envio de planilha (regra de carteira parada)."""
    return _requisicao("GET", "/consultores/resumo")


def buscar_series() -> list:
    """Histórico mensal de todas as séries (fotografias da carteira)."""
    return _requisicao("GET", "/fotografias/mensal")


def gravar_previsoes(previsoes: list) -> int:
    """Envia as previsões novas. O backend apaga as antigas e grava estas."""
    resposta = _requisicao("POST", "/previsoes/lote", previsoes)
    return resposta["gravadas"]


def gravar_insights(insights: list) -> int:
    """Envia a lista nova de insights. O backend apaga os antigos e grava estes."""
    resposta = _requisicao("POST", "/insights/lote", insights)
    return resposta["gravados"]
