"""Serviço de dados do Kairós (FastAPI). É a porta de entrada da camada Python.

Como rodar (com o banco ligado):
    cd data-python
    .venv/bin/python api.py           (Windows: .venv\\Scripts\\python api.py)
ou, com recarga automática ao editar o código:
    .venv/bin/uvicorn api:app --reload --port 8000

Endereços:
    GET  /health   o serviço e o banco estão de pé? (aberto, para o monitoramento da nuvem)
    GET  /docs     documentação interativa (Swagger UI), gerada a partir das rotas e dos modelos Pydantic
    GET  /redoc    a mesma documentação, em formato de leitura

Quem chama: SÓ o backend (Java). O navegador nunca fala com o Python. Toda rota de dados exige o
cabeçalho X-Chave-Servico com a chave KAIROS_PYTHON_CHAVE, que só o backend conhece. O backend
confere login, perfil e formato antes de chamar; o Python confere de novo antes de gravar.
"""

import logging
import secrets
import threading
from contextlib import asynccontextmanager
from datetime import date

import uvicorn
from fastapi import BackgroundTasks, Depends, FastAPI, HTTPException, Request, Response, Security
from fastapi.responses import JSONResponse
from fastapi.security import APIKeyHeader
from pydantic import BaseModel, Field
from sqlalchemy import func, select, text
from sqlalchemy.exc import IntegrityError

import analise
import banco
import carteira
import config
import exemplos
import fotografia
import main
import monte_carlo

log = logging.getLogger("kairos")


@asynccontextmanager
async def ciclo_de_vida(app: FastAPI):
    """Roda uma vez, quando o serviço sobe: cria as tabelas, os dados de exemplo e a fotografia do dia."""
    if not config.CHAVE_SERVICO:
        raise RuntimeError("Defina KAIROS_PYTHON_CHAVE (no data-python/.env ou no backend/.env): "
                           "é a chave que o backend usa para chamar este serviço.")
    banco.criar_tabelas()
    removidos = exemplos.popular(config.DADOS_EXEMPLO)
    with banco.sessao() as s:
        ligados = carteira.vincular_envio_antigo(s)  # envio de antes do vínculo cliente-envio (só se houver um)
    if ligados:
        log.warning("Envio antigo ligado a %s clientes.", ligados)
    fotografia.registrar_hoje()
    with banco.sessao() as s:
        sem_sinais = not s.scalar(select(func.count()).select_from(banco.Insight))
        tem_clientes = bool(s.scalar(select(func.count()).select_from(banco.Cliente)))
    if removidos:
        log.warning("Dados de exemplo removidos: %s clientes.", removidos)
    if (sem_sinais and tem_clientes) or (removidos and tem_clientes):
        # Primeira subida (ou saíram os exemplos e sobraram clientes reais): calcula sinais e previsões em
        # segundo plano (o serviço já atende enquanto isso). Sem clientes não há o que calcular.
        threading.Thread(target=_recalcular_no_log, daemon=True).start()
    yield


app = FastAPI(
    title="Kairós: serviço de dados",
    description="Limpeza, gravação e análise da carteira. Chamado só pelo backend, com o cabeçalho X-Chave-Servico.",
    version="1.0.0",
    lifespan=ciclo_de_vida,
)

# auto_error=False: a falta da chave é tratada em verificar_chave, com mensagem em português.
_cabecalho_chave = APIKeyHeader(name="X-Chave-Servico", auto_error=False)


def verificar_chave(chave: str | None = Security(_cabecalho_chave)):
    # compare_digest compara em tempo constante: não deixa adivinhar a chave pelo tempo da resposta.
    if not chave or not secrets.compare_digest(chave, config.CHAVE_SERVICO):
        raise HTTPException(401, "Chave do serviço ausente ou errada.")


protegido = [Depends(verificar_chave)]


@app.exception_handler(carteira.Recusado)
def recusado(request: Request, erro: carteira.Recusado):
    return JSONResponse(status_code=erro.status, content={"detail": erro.mensagem})


@app.exception_handler(IntegrityError)
def conflito(request: Request, erro: IntegrityError):
    # O banco recusou (chave única, chave estrangeira): conflito com outro registro, não erro do servidor.
    return JSONResponse(status_code=409, content={"detail": "O banco recusou a gravação: conflito com outro registro."})


def _recalcular_no_log():
    try:
        log.warning("Análise: %s", main.recalcular())
    except Exception as erro:  # em segundo plano ninguém está esperando a resposta: só registra
        log.warning("Análise em segundo plano falhou: %s", erro)


# ---------------------------------------------------------------------------
# Modelos (Pydantic): o formato do JSON que cada rota aceita. O FastAPI valida sozinho
# (tipo errado ou campo faltando = 422) e usa estes modelos para montar o /docs.
# ---------------------------------------------------------------------------

class LinhaPlanilha(BaseModel):
    codigo: str | None = None
    consultor: str | None = None
    segmento: str | None = None
    nivel: str | None = None
    faixaFaturamento: str | None = None
    faturamento: float | None = None
    servicos: list[str] | str | None = None
    nome: str | None = None
    email: str | None = None
    telefone: str | None = None
    valorMensal: float | str | None = None


class Lote(BaseModel):
    nomeArquivo: str | None = None
    consultorId: int | None = Field(None, description="Consultor do usuário que enviou (o backend descobre pelo login).")
    clientes: list[LinhaPlanilha] = Field(min_length=1, max_length=20000)


class ResultadoLote(BaseModel):
    criados: int
    atualizados: int
    descartados: list[dict]


class EdicaoCliente(BaseModel):
    nome: str | None = None
    email: str | None = None
    telefone: str | None = None
    segmento: str | None = None
    nivel: str | None = None
    faturamento: float | None = None
    faixaFaturamento: str | None = None


class NovoCliente(EdicaoCliente):
    codigo: str | None = Field(None, description="Se vazio, o serviço gera um (CAD-0001...).")
    consultorId: int | None = Field(None, description="Consultor responsável (o backend completa com o do login).")


class NovoContrato(BaseModel):
    valor: float | None = None
    dataInicio: date | str | None = None
    status: int | None = None


class Status(BaseModel):
    status: int


class NovoServico(BaseModel):
    categoria: str | None = None
    nome: str | None = None
    descricao: str | None = None


class NovoAtendimento(BaseModel):
    resumo: str | None = None
    proximoPasso: str | None = None
    retornoEm: date | str | None = None
    autor: str | None = Field(None, description="Nome do consultor logado (o backend descobre pelo login).")


class Retorno(BaseModel):
    feito: bool


class DadosNecessidade(BaseModel):
    nome: str | None = None
    segmento: str | None = None
    porteMinimo: str | None = None
    importancia: str | None = None
    atendidaPor: str | None = None
    motivo: str | None = None
    pergunta: str | None = None


class Preco(BaseModel):
    nome: str | None = None
    valorMensal: float | None = None


class NovoConsultor(BaseModel):
    nome: str | None = None


class MonteCarlo(BaseModel):
    premissas: dict[str, float] = {}
    segmento: str | None = ""
    meta: float | None = None


class Criado(BaseModel):
    id: int


SEM_CONTEUDO = Response(status_code=204)


# ---------------------------------------------------------------------------
# Rotas
# ---------------------------------------------------------------------------

@app.get("/health", tags=["serviço"])
def health():
    """O serviço respondeu e o banco também. Aberto (sem chave): é o que a nuvem consulta para saber se está vivo."""
    try:
        with banco.engine.connect() as conexao:
            conexao.execute(text("SELECT 1"))
        return {"status": "ok", "banco": "ok"}
    except Exception:
        return JSONResponse(status_code=503, content={"status": "erro", "banco": "sem conexão"})


@app.post("/clientes/lote", response_model=ResultadoLote, dependencies=protegido, tags=["planilha"])
def lote(dados: Lote, segundo_plano: BackgroundTasks):
    """Limpa as linhas, grava os clientes (upsert pelo código) e recalcula os sinais em segundo plano."""
    resultado = main.processar_lote(dados.nomeArquivo, dados.consultorId,
                                    [linha.model_dump() for linha in dados.clientes])
    segundo_plano.add_task(_recalcular_no_log)  # roda depois que a resposta já foi enviada
    return resultado


@app.post("/clientes", status_code=201, response_model=Criado, dependencies=protegido, tags=["clientes"])
def criar_cliente(dados: NovoCliente):
    """Cadastra um cliente à mão (sem planilha). Código repetido ou e-mail de outro cliente = 409."""
    with banco.sessao() as s:
        novo = carteira.criar_cliente(s, dados.model_dump(), dados.consultorId)
    fotografia.registrar_hoje()
    return {"id": novo}


@app.put("/clientes/{id}", status_code=204, dependencies=protegido, tags=["clientes"])
def editar_cliente(id: int, dados: EdicaoCliente):
    with banco.sessao() as s:
        carteira.editar_cliente(s, id, dados.model_dump())
    fotografia.registrar_hoje()
    return SEM_CONTEUDO


@app.delete("/clientes/{id}", status_code=204, dependencies=protegido, tags=["clientes"])
def excluir_cliente(id: int):
    with banco.sessao() as s:
        carteira.excluir_cliente(s, id)
    fotografia.registrar_hoje()
    return SEM_CONTEUDO


@app.post("/clientes/{id}/contratos", status_code=201, response_model=Criado, dependencies=protegido, tags=["contratos"])
def criar_contrato(id: int, dados: NovoContrato):
    with banco.sessao() as s:
        novo = carteira.criar_contrato(s, id, dados.model_dump())
    fotografia.registrar_hoje()
    return {"id": novo}


@app.patch("/contratos/{id}/status", status_code=204, dependencies=protegido, tags=["contratos"])
def mudar_status(id: int, dados: Status):
    with banco.sessao() as s:
        carteira.mudar_status(s, id, dados.status)
    fotografia.registrar_hoje()
    return SEM_CONTEUDO


@app.delete("/contratos/{id}", status_code=204, dependencies=protegido, tags=["contratos"])
def excluir_contrato(id: int):
    with banco.sessao() as s:
        carteira.excluir_contrato(s, id)
    fotografia.registrar_hoje()
    return SEM_CONTEUDO


@app.post("/contratos/{id}/servicos", status_code=201, response_model=Criado, dependencies=protegido, tags=["contratos"])
def adicionar_servico(id: int, dados: NovoServico):
    with banco.sessao() as s:
        return {"id": carteira.adicionar_servico(s, id, dados.model_dump())}


@app.delete("/servicos/{id}", status_code=204, dependencies=protegido, tags=["contratos"])
def excluir_servico(id: int):
    with banco.sessao() as s:
        carteira.excluir_servico(s, id)
    return SEM_CONTEUDO


@app.post("/clientes/{id}/atendimentos", status_code=201, response_model=Criado, dependencies=protegido, tags=["atendimentos"])
def registrar_atendimento(id: int, dados: NovoAtendimento):
    with banco.sessao() as s:
        return {"id": carteira.registrar_atendimento(s, id, dados.model_dump())}


@app.patch("/atendimentos/{id}/retorno", status_code=204, dependencies=protegido, tags=["atendimentos"])
def marcar_retorno(id: int, dados: Retorno):
    with banco.sessao() as s:
        carteira.marcar_retorno(s, id, dados.feito)
    return SEM_CONTEUDO


@app.delete("/atendimentos/{id}", status_code=204, dependencies=protegido, tags=["atendimentos"])
def excluir_atendimento(id: int):
    with banco.sessao() as s:
        carteira.excluir_atendimento(s, id)
    return SEM_CONTEUDO


@app.post("/necessidades", status_code=201, response_model=Criado, dependencies=protegido, tags=["referência"])
def criar_necessidade(dados: DadosNecessidade):
    with banco.sessao() as s:
        return {"id": carteira.criar_necessidade(s, dados.model_dump())}


@app.put("/necessidades/{id}", status_code=204, dependencies=protegido, tags=["referência"])
def atualizar_necessidade(id: int, dados: DadosNecessidade):
    with banco.sessao() as s:
        carteira.atualizar_necessidade(s, id, dados.model_dump())
    return SEM_CONTEUDO


@app.delete("/necessidades/{id}", status_code=204, dependencies=protegido, tags=["referência"])
def excluir_necessidade(id: int):
    with banco.sessao() as s:
        carteira.excluir_necessidade(s, id)
    return SEM_CONTEUDO


@app.put("/precos", status_code=204, dependencies=protegido, tags=["referência"])
def salvar_precos(precos: list[Preco]):
    """Grava os preços e recalcula a receita estimada de toda a carteira."""
    with banco.sessao() as s:
        carteira.salvar_precos(s, [p.model_dump() for p in precos])
    fotografia.registrar_hoje()
    return SEM_CONTEUDO


@app.post("/consultores", status_code=201, response_model=Criado, dependencies=protegido, tags=["referência"])
def criar_consultor(dados: NovoConsultor):
    with banco.sessao() as s:
        return {"id": carteira.criar_consultor(s, dados.nome)}


@app.post("/analise/recalcular", dependencies=protegido, tags=["análise"])
def recalcular():
    """Fotografia do dia, previsões de 6 meses e as 11 regras de sinais. Espera terminar."""
    return main.recalcular()


@app.get("/analise/estatisticas", dependencies=protegido, tags=["análise"])
def estatisticas():
    """Média, mediana, desvio padrão, amplitude, coeficiente de variação e quartis da carteira e de cada segmento."""
    return analise.estatisticas()


@app.post("/cenarios/monte-carlo", dependencies=protegido, tags=["análise"])
def simular(dados: MonteCarlo):
    """2.000 simulações dos próximos 6 meses com as premissas da tela de Cenários. Não grava nada."""
    return monte_carlo.via_banco(dados.model_dump())


if __name__ == "__main__":
    uvicorn.run(app, host=config.HOST, port=config.PORTA)
