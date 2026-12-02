"""Acesso ao banco com SQLAlchemy (driver psycopg).

O Python é dono dos DADOS ANALÍTICOS: clientes, contratos, serviços, consultores, atendimentos,
necessidades, preços, envios (telemetria), fotografias, previsões e sinais. Ele cria essas tabelas
e é o único que grava nelas. O backend (Java) só LÊ essas tabelas e só grava a de usuários.

Os nomes de tabelas e colunas são os mesmos que o Hibernate (backend) espera: o backend sobe com
ddl-auto=validate e confere, coluna por coluna, que este esquema bate com as entidades Java.
"""

from contextlib import contextmanager
from datetime import date, datetime

import pandas as pd
from sqlalchemy import (CHAR, Boolean, Date, DateTime, Double, ForeignKey, Integer, Numeric, String,
                        UniqueConstraint, create_engine, inspect, text)
from sqlalchemy.engine import make_url
from sqlalchemy.orm import DeclarativeBase, Mapped, Session, mapped_column, relationship

import config


def url_do_banco(url: str, usuario: str, senha: str):
    """Converte a URL do Java para o SQLAlchemy.

    jdbc:postgresql://servidor:5432/kairos?sslmode=require
      -> postgresql+psycopg://usuario:senha@servidor:5432/kairos?sslmode=require
    Qualquer outra URL (ex.: sqlite:// dos testes) passa direto.
    """
    if url.startswith("jdbc:"):
        url = url[len("jdbc:"):]
    destino = make_url(url)
    if destino.drivername == "postgresql":
        destino = destino.set(drivername="postgresql+psycopg", username=usuario, password=senha)
    return destino


# pool_pre_ping: antes de usar uma conexão guardada, confere se ela ainda está viva
# (o banco na nuvem derruba conexões paradas). Evita o erro "server closed the connection".
engine = create_engine(url_do_banco(config.DB_URL, config.DB_USER, config.DB_PASSWORD), pool_pre_ping=True)


def trocar_banco(url: str):
    """Aponta o módulo para outro banco. Usado pelos testes (SQLite em memória)."""
    global engine
    engine = create_engine(url)
    return engine


class Base(DeclarativeBase):
    pass


# ---------------------------------------------------------------------------
# Tabelas. Cada classe é uma tabela; cada mapped_column, uma coluna.
# Mapped[int | None] = a coluna aceita vazio (NULL).
# ---------------------------------------------------------------------------

class Consultor(Base):
    __tablename__ = "consultor"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    nome: Mapped[str] = mapped_column(String(255), nullable=False)
    area: Mapped[int] = mapped_column(Integer, nullable=False, default=0)


class Cliente(Base):
    __tablename__ = "clientes"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    # Código do cliente na planilha: é o que identifica o cliente no reenvio (upsert pelo código).
    codigo: Mapped[str | None] = mapped_column(String(255), unique=True)
    nome: Mapped[str] = mapped_column(String(255), nullable=False)
    segmento: Mapped[str] = mapped_column(String(255), nullable=False)
    email: Mapped[str | None] = mapped_column(String(255), unique=True)
    telefone: Mapped[str | None] = mapped_column(String(255))
    nivel: Mapped[str | None] = mapped_column(CHAR(1))
    faturamento: Mapped[float | None] = mapped_column(Numeric(15, 2))
    # Texto da faixa como veio ("360 mil a 4,8 milhões") e o número de referência dela (limpeza.faixa_referencia).
    faixa_faturamento: Mapped[str | None] = mapped_column(String(255))
    faixa_ordem: Mapped[float | None] = mapped_column(Double)
    data_cadastro: Mapped[date | None] = mapped_column(Date, default=date.today)
    consultor_id: Mapped[int | None] = mapped_column(ForeignKey("consultor.id"))

    consultor: Mapped[Consultor | None] = relationship()


class Contrato(Base):
    __tablename__ = "contrato"
    # Status: 0 = pendente, 1 = ativo, 2 = encerrado (iguais ao Contrato.java).
    PENDENTE, ATIVO, ENCERRADO = 0, 1, 2
    # Origem: None = cadastrado à mão; "planilha" = valor mensal da planilha; "estimado" = soma dos preços.
    ORIGEM_PLANILHA, ORIGEM_ESTIMADO = "planilha", "estimado"

    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    data_inicio: Mapped[date | None] = mapped_column(Date, default=date.today)
    # "valor" e não "value": value é palavra reservada do SQL.
    valor: Mapped[float] = mapped_column(Double, nullable=False)
    status: Mapped[int] = mapped_column(Integer, nullable=False)
    origem: Mapped[str | None] = mapped_column(String(255))
    cliente_id: Mapped[int | None] = mapped_column(ForeignKey("clientes.id"))

    @property
    def automatico(self) -> bool:
        return self.origem is not None


class Servico(Base):
    __tablename__ = "servico"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    nome: Mapped[str] = mapped_column(String(255), nullable=False)
    categoria: Mapped[str] = mapped_column(String(255), nullable=False)
    descricao: Mapped[str] = mapped_column(String(255), nullable=False, default="")
    cliente_id: Mapped[int | None] = mapped_column(ForeignKey("clientes.id"))
    # Sem contrato = serviço que veio da planilha.
    contrato_id: Mapped[int | None] = mapped_column(ForeignKey("contrato.id"))


class Telemetria(Base):
    """Um envio de planilha (bloco "Últimos envios" do painel e histórico da tela /upload)."""
    __tablename__ = "telemetria"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    data_upload: Mapped[datetime | None] = mapped_column(DateTime, default=datetime.now)
    nome_arquivo: Mapped[str] = mapped_column(String(255), nullable=False)
    registros_processados: Mapped[int] = mapped_column(Integer, nullable=False)
    status: Mapped[str | None] = mapped_column(String(255))
    consultor_id: Mapped[int | None] = mapped_column(ForeignKey("consultor.id"))


class EnvioCliente(Base):
    """Quais clientes vieram em cada envio de planilha (o painel "só desta planilha").

    O cliente é um só na carteira (identificado pelo código): quem aparece em duas planilhas tem duas linhas
    aqui, e os dados dele são os do último envio.
    """
    __tablename__ = "envio_clientes"
    telemetria_id: Mapped[int] = mapped_column(ForeignKey("telemetria.id"), primary_key=True)
    cliente_id: Mapped[int] = mapped_column(ForeignKey("clientes.id"), primary_key=True)


class Insight(Base):
    __tablename__ = "insights"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    tipo: Mapped[str] = mapped_column(String(255), nullable=False)
    descricao: Mapped[str] = mapped_column(String(255), nullable=False)
    data_geracao: Mapped[date | None] = mapped_column(Date, default=date.today)
    cliente_id: Mapped[int | None] = mapped_column(ForeignKey("clientes.id"))
    contrato_id: Mapped[int | None] = mapped_column(ForeignKey("contrato.id"))


class Previsao(Base):
    __tablename__ = "previsoes"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    recorte: Mapped[str] = mapped_column(String(255), nullable=False)
    chave: Mapped[str] = mapped_column(String(255), nullable=False)
    metrica: Mapped[str] = mapped_column(String(255), nullable=False)
    metodo: Mapped[str] = mapped_column(String(255), nullable=False)
    principal: Mapped[bool] = mapped_column(Boolean, nullable=False)
    erro: Mapped[float | None] = mapped_column(Double)
    mes: Mapped[date] = mapped_column(Date, nullable=False)  # primeiro dia do mês previsto
    valor: Mapped[float] = mapped_column(Double, nullable=False)
    inferior: Mapped[float] = mapped_column(Double, nullable=False)
    superior: Mapped[float] = mapped_column(Double, nullable=False)
    gerada_em: Mapped[date | None] = mapped_column(Date, default=date.today)


class Fotografia(Base):
    """Um número da carteira num dia (ver fotografia.py). Formato longo: uma linha por valor."""
    __tablename__ = "fotografias"
    __table_args__ = (UniqueConstraint("data", "recorte", "chave", "metrica"),)
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    data: Mapped[date] = mapped_column(Date, nullable=False)
    recorte: Mapped[str] = mapped_column(String(255), nullable=False)
    chave: Mapped[str] = mapped_column(String(255), nullable=False)
    metrica: Mapped[str] = mapped_column(String(255), nullable=False)
    valor: Mapped[float] = mapped_column(Double, nullable=False)
    exemplo: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)


class PrecoServico(Base):
    __tablename__ = "precos_servicos"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    nome: Mapped[str] = mapped_column(String(255), nullable=False, unique=True)
    valor_mensal: Mapped[float] = mapped_column(Double, nullable=False)
    exemplo: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)


class Necessidade(Base):
    __tablename__ = "necessidades"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    nome: Mapped[str] = mapped_column(String(255), nullable=False)
    segmento: Mapped[str] = mapped_column(String(255), nullable=False)
    porte_minimo: Mapped[str] = mapped_column(String(255), nullable=False)
    importancia: Mapped[str] = mapped_column(String(255), nullable=False)
    atendida_por: Mapped[str] = mapped_column(String(255), nullable=False)
    motivo: Mapped[str] = mapped_column(String(500), nullable=False)
    pergunta: Mapped[str] = mapped_column(String(300), nullable=False)
    referencia_inicial: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)


class Atendimento(Base):
    __tablename__ = "atendimentos"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    cliente_id: Mapped[int] = mapped_column(ForeignKey("clientes.id"), nullable=False)
    data: Mapped[date] = mapped_column(Date, nullable=False, default=date.today)
    autor: Mapped[str] = mapped_column(String(255), nullable=False)
    resumo: Mapped[str] = mapped_column(String(1000), nullable=False)
    proximo_passo: Mapped[str | None] = mapped_column(String(255))
    retorno_em: Mapped[date | None] = mapped_column(Date)
    retorno_feito: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)


def criar_tabelas():
    """Cria as tabelas que ainda não existem (as que existem ficam como estão, com os dados)."""
    Base.metadata.create_all(engine)


@contextmanager
def sessao():
    """Uma transação: grava tudo no fim (commit) ou nada, se der erro no meio (rollback).

    Uso:
        with banco.sessao() as s:
            s.add(Cliente(...))
    """
    with Session(engine) as s:
        with s.begin():
            yield s


# ---------------------------------------------------------------------------
# Leitura para a análise: tabelas inteiras como DataFrame do pandas.
# ---------------------------------------------------------------------------

def ler(sql: str, **parametros) -> pd.DataFrame:
    with engine.connect() as conexao:
        return pd.read_sql(text(sql), conexao, params=parametros)


def tem_tabela(nome: str) -> bool:
    return inspect(engine).has_table(nome)
