"""Gravação dos dados da carteira: o Python é a única camada que grava fora da tabela de usuários.

O backend recebe a requisição do navegador, confere login, perfil e formato (Bean Validation) e só então
chama a rota do Python (api.py), que chega aqui. Mesmo assim cada função confere de novo o que importa
para o banco: nada é gravado só porque o chamador disse que estava certo.

Erros de regra de negócio viram Recusado(status, mensagem); o api.py transforma em resposta HTTP
(400 = dado inválido, 404 = não encontrado, 409 = conflito com outro registro).
"""

from datetime import date

from sqlalchemy import delete, func, select

import limpeza
from banco import (Atendimento, Cliente, Consultor, Contrato, EnvioCliente, Insight, Necessidade, PrecoServico,
                   Servico, Telemetria)


class Recusado(Exception):
    def __init__(self, status: int, mensagem: str):
        super().__init__(mensagem)
        self.status = status
        self.mensagem = mensagem


def _buscar(s, modelo, id_: int, nome: str):
    objeto = s.get(modelo, id_)
    if objeto is None:
        raise Recusado(404, f"{nome} {id_} não encontrado.")
    return objeto


def _email_livre(s, email: str, id_atual: int | None, mensagem: str):
    outro = s.scalar(select(Cliente).where(func.lower(Cliente.email) == email.lower()))
    if outro is not None and outro.id != id_atual:
        raise Recusado(409, mensagem.format(outro=outro.codigo or outro.nome))


def _consultor_por_nome(s, nome: str, cache: dict) -> Consultor:
    """'Consultor responsável' da planilha: acha pelo nome (sem diferenciar maiúsculas) ou cria."""
    chave = nome.lower()
    if chave not in cache:
        consultor = s.scalar(select(Consultor).where(func.lower(Consultor.nome) == chave).order_by(Consultor.id))
        if consultor is None:
            consultor = Consultor(nome=nome, area=0)
            s.add(consultor)
            s.flush()  # flush: manda o INSERT agora, para o consultor ganhar id
        cache[chave] = consultor
    return cache[chave]


# ---------------------------------------------------------------------------
# Receita dos clientes da planilha
#
# A planilha traz os serviços contratados, mas não traz contrato. Sem contrato, a receita (soma dos
# contratos ativos) seria zero. Por isso cada cliente da planilha ganha um contrato AUTOMÁTICO:
#   1. a planilha trouxe "Valor mensal"            -> contrato "planilha" com esse valor;
#   2. senão, e o cliente não tem contrato à mão   -> contrato "estimado" = soma dos preços dos serviços;
#   3. senão, nenhum contrato automático.
# ---------------------------------------------------------------------------

def chave_servico(nome: str | None) -> str:
    """'Link  dedicado ' -> 'link dedicado': o mesmo serviço escrito de jeitos diferentes."""
    return " ".join((nome or "").split()).lower()


def _precos(s) -> dict:
    return {chave_servico(p.nome): p.valor_mensal for p in s.scalars(select(PrecoServico))}


def _contratos_de(s, cliente_id: int) -> list[Contrato]:
    return list(s.scalars(select(Contrato).where(Contrato.cliente_id == cliente_id)))


def _novo_automatico(cliente: Cliente) -> Contrato:
    return Contrato(cliente_id=cliente.id, valor=0, status=Contrato.ATIVO,
                    data_inicio=cliente.data_cadastro or date.today())


def sincronizar_receita(s, cliente: Cliente, valor_mensal: float | None):
    automatico = next((c for c in _contratos_de(s, cliente.id) if c.automatico), None)
    if valor_mensal is not None and valor_mensal > 0:
        contrato = automatico or _novo_automatico(cliente)
        contrato.origem, contrato.valor, contrato.status = Contrato.ORIGEM_PLANILHA, valor_mensal, Contrato.ATIVO
        s.add(contrato)
        return
    # A planilha nova não trouxe valor: o valor antigo da planilha não vale mais.
    if automatico is not None and automatico.origem == Contrato.ORIGEM_PLANILHA:
        s.delete(automatico)
        s.flush()
    recalcular_estimado(s, cliente)


def recalcular_estimado(s, cliente: Cliente, precos: dict | None = None):
    """Refaz o contrato estimado (preço mudou, contrato à mão criado ou apagado...)."""
    contratos = _contratos_de(s, cliente.id)
    automatico = next((c for c in contratos if c.automatico), None)
    if automatico is not None and automatico.origem == Contrato.ORIGEM_PLANILHA:
        return  # o valor da planilha só muda com uma planilha nova
    precos = _precos(s) if precos is None else precos
    servicos = s.scalars(select(Servico).where(Servico.cliente_id == cliente.id, Servico.contrato_id.is_(None)))
    estimado = sum(precos.get(chave_servico(sv.nome), 0.0) for sv in servicos)
    tem_contrato_a_mao = any(not c.automatico for c in contratos)
    if tem_contrato_a_mao or estimado <= 0:
        if automatico is not None:
            s.delete(automatico)
        return
    contrato = automatico or _novo_automatico(cliente)
    contrato.origem, contrato.valor, contrato.status = Contrato.ORIGEM_ESTIMADO, estimado, Contrato.ATIVO
    s.add(contrato)


def recalcular_todos(s):
    precos = _precos(s)
    for cliente in s.scalars(select(Cliente)).all():
        recalcular_estimado(s, cliente, precos)


# ---------------------------------------------------------------------------
# Clientes
# ---------------------------------------------------------------------------

def salvar_lote(s, nome_arquivo: str | None, consultor_id: int | None, linhas: list[dict]) -> dict:
    """Grava a planilha: limpa (limpeza.py), faz upsert pelo código e registra o envio.

    Tudo numa transação só (banco.sessao): se um cliente der erro, nada do envio é gravado.
    """
    clientes, descartes = limpeza.limpar_lote(linhas)
    if not clientes:
        raise Recusado(400, "Nenhuma linha válida no envio: " + "; ".join(d["motivo"] for d in descartes[:3]))

    # Quem enviou: o consultor ligado ao usuário logado (o backend manda); senão, o primeiro cadastrado.
    quem_enviou = s.get(Consultor, consultor_id) if consultor_id else None
    if quem_enviou is None:
        quem_enviou = s.scalar(select(Consultor).order_by(Consultor.id))
    if quem_enviou is None:
        quem_enviou = Consultor(nome="Consultor padrão", area=0)
        s.add(quem_enviou)

    s.flush()  # o consultor "padrão", se acabou de ser criado, precisa de id
    envio = Telemetria(nome_arquivo=(nome_arquivo or "planilha")[:255], registros_processados=len(linhas),
                       status="PROCESSADO", consultor_id=quem_enviou.id)
    s.add(envio)
    s.flush()  # o envio ganha id: cada cliente do laço é ligado a ele (o painel "desta planilha")

    cache_consultores = {}
    criados = atualizados = 0
    for linha in clientes:
        cliente = s.scalar(select(Cliente).where(Cliente.codigo == linha["codigo"]))
        if cliente is None:
            cliente = Cliente(codigo=linha["codigo"], data_cadastro=date.today())
            criados += 1
        else:
            atualizados += 1
        # Sem nome na planilha: cliente novo usa o código; cliente que já existe mantém o nome que tem.
        if linha["nome"]:
            cliente.nome = linha["nome"]
        elif not cliente.nome:
            cliente.nome = f"Cliente {linha['codigo']}"
        cliente.segmento = linha["segmento"]
        cliente.nivel = linha["nivel"]
        cliente.faixa_faturamento = linha["faixaFaturamento"]
        cliente.faixa_ordem = linha["faixaOrdem"]
        cliente.faturamento = linha["faturamento"]
        if linha["email"]:
            _email_livre(s, linha["email"], cliente.id,
                         f"Cliente {linha['codigo']}: o e-mail {linha['email']} já é do cliente {{outro}}. "
                         "Cada cliente precisa de um e-mail diferente (ou deixe em branco).")
            cliente.email = linha["email"]
        if linha["telefone"]:
            cliente.telefone = linha["telefone"]
        cliente.consultor = _consultor_por_nome(s, linha["consultor"], cache_consultores)
        s.add(cliente)
        s.flush()
        s.add(EnvioCliente(telemetria_id=envio.id, cliente_id=cliente.id))

        # Serviços da planilha: a planilha é a fonte da verdade, então a lista é substituída.
        # Os serviços ligados a contratos (cadastrados na tela) ficam.
        s.execute(delete(Servico).where(Servico.cliente_id == cliente.id, Servico.contrato_id.is_(None)))
        s.add_all(Servico(categoria=nome, nome=nome, descricao="", cliente_id=cliente.id) for nome in linha["servicos"])
        s.flush()
        sincronizar_receita(s, cliente, linha["valorMensal"])

    s.flush()
    return {"criados": criados, "atualizados": atualizados, "descartados": descartes}


def _campos_do_formulario(s, dados: dict, id_atual: int | None) -> dict:
    """Confere e padroniza os campos do formulário de cliente (usado ao criar e ao editar)."""
    nome = limpeza.limpar_texto(dados.get("nome"))
    segmento = limpeza.padronizar_segmento(dados.get("segmento"))
    if not nome or not segmento:
        raise Recusado(400, "Nome e segmento são obrigatórios.")
    email = None
    if limpeza.limpar_texto(dados.get("email")):
        email = limpeza.padronizar_email(dados.get("email"))
        if email is None:
            raise Recusado(400, "E-mail inválido. Use o formato nome@dominio.com.")
        _email_livre(s, email, id_atual, "Já existe outro cliente com o e-mail " + email + ".")
    nivel = None
    if limpeza.limpar_texto(dados.get("nivel")):
        nivel = limpeza.padronizar_nivel(dados.get("nivel"))
        if nivel is None:
            raise Recusado(400, "Nível inválido. Use A, B ou C.")
    faturamento = dados.get("faturamento")
    if faturamento is not None and faturamento < 0:
        raise Recusado(400, "Faturamento não pode ser negativo.")
    faixa = limpeza.limpar_texto(dados.get("faixaFaturamento"))
    return {"nome": nome, "segmento": segmento, "email": email, "nivel": nivel,
            "telefone": limpeza.limpar_texto(dados.get("telefone")), "faturamento": faturamento,
            "faixa_faturamento": faixa, "faixa_ordem": limpeza.faixa_referencia(faixa)}


def _codigo_novo(s) -> str:
    """Código para o cliente cadastrado à mão sem código: CAD-0001, CAD-0002... (o primeiro que estiver livre)."""
    n = (s.scalar(select(func.count()).select_from(Cliente)) or 0) + 1
    while s.scalar(select(Cliente.id).where(Cliente.codigo == f"CAD-{n:04d}")) is not None:
        n += 1
    return f"CAD-{n:04d}"


def criar_cliente(s, dados: dict, consultor_id: int | None) -> int:
    """Cadastro de um cliente pela tela (um por vez, ao contrário da planilha, que manda vários).

    O código é o que identifica o cliente num reenvio de planilha: se vier preenchido e já existir, é 409
    (a tela de cadastro nunca sobrescreve um cliente; para isso existe a edição).
    """
    campos = _campos_do_formulario(s, dados, None)
    codigo = limpeza.limpar_texto(dados.get("codigo"))
    if codigo is None:
        codigo = _codigo_novo(s)
    elif s.scalar(select(Cliente.id).where(Cliente.codigo == codigo)) is not None:
        raise Recusado(409, f"Já existe um cliente com o código {codigo}.")
    consultor = None
    if consultor_id is not None:
        consultor = _buscar(s, Consultor, consultor_id, "Consultor")
    cliente = Cliente(codigo=codigo, consultor=consultor, data_cadastro=date.today(), **campos)
    s.add(cliente)
    s.flush()  # o INSERT acontece agora: o cliente ganha id
    return cliente.id


def vincular_envio_antigo(s) -> int:
    """Envios de antes do vínculo cliente-envio: se há UM só envio e nenhum vínculo, liga a ele os clientes que
    vieram de planilha (não os de exemplo nem os cadastrados à mão, CAD-xxxx). Com mais de um envio não dá para
    saber qual cliente veio de qual, então não adivinha. Devolve quantos vínculos criou."""
    envios = list(s.scalars(select(Telemetria.id)))
    if len(envios) != 1 or s.scalar(select(func.count()).select_from(EnvioCliente)):
        return 0
    ids = s.scalars(select(Cliente.id).where(
        Cliente.codigo.is_not(None), ~Cliente.codigo.like("CAD-%"),
        (Cliente.email.is_(None)) | (~func.lower(Cliente.email).like("%@exemplo.kairos")))).all()
    s.add_all(EnvioCliente(telemetria_id=envios[0], cliente_id=i) for i in ids)
    return len(ids)


def editar_cliente(s, id_: int, dados: dict):
    cliente = _buscar(s, Cliente, id_, "Cliente")
    for campo, valor in _campos_do_formulario(s, dados, id_).items():
        setattr(cliente, campo, valor)


def excluir_cliente(s, id_: int):
    """Apaga o cliente e o que depende dele. A ordem importa por causa das chaves estrangeiras:
    sinais -> atendimentos -> serviços -> contratos -> cliente."""
    cliente = _buscar(s, Cliente, id_, "Cliente")
    s.execute(delete(EnvioCliente).where(EnvioCliente.cliente_id == id_))
    s.execute(delete(Insight).where(Insight.cliente_id == id_))
    s.execute(delete(Atendimento).where(Atendimento.cliente_id == id_))
    s.execute(delete(Servico).where(Servico.cliente_id == id_))
    s.execute(delete(Contrato).where(Contrato.cliente_id == id_))
    s.delete(cliente)


# ---------------------------------------------------------------------------
# Contratos e serviços
# ---------------------------------------------------------------------------

def _validar_status(status) -> int:
    if status not in (Contrato.PENDENTE, Contrato.ATIVO, Contrato.ENCERRADO):
        raise Recusado(400, "Status inválido. Use 0 (pendente), 1 (ativo) ou 2 (encerrado).")
    return status


def _nao_automatico(contrato: Contrato):
    if contrato.automatico:
        raise Recusado(400, "Este contrato vem da planilha: ele muda com o próximo envio ou com os preços dos serviços.")


def criar_contrato(s, cliente_id: int, dados: dict) -> int:
    cliente = _buscar(s, Cliente, cliente_id, "Cliente")
    valor = dados.get("valor")
    if valor is None or valor <= 0:
        raise Recusado(400, "Informe um valor maior que zero.")
    status = Contrato.PENDENTE if dados.get("status") is None else _validar_status(dados.get("status"))
    inicio = limpeza.normalizar_data(dados.get("dataInicio")) or date.today()
    contrato = Contrato(cliente_id=cliente.id, valor=valor, status=status, data_inicio=inicio)
    s.add(contrato)
    s.flush()
    # Primeiro contrato à mão: a receita estimada pela planilha deixa de valer para este cliente.
    recalcular_estimado(s, cliente)
    return contrato.id


def mudar_status(s, id_: int, status) -> None:
    contrato = _buscar(s, Contrato, id_, "Contrato")
    _nao_automatico(contrato)
    contrato.status = _validar_status(status)


def excluir_contrato(s, id_: int):
    contrato = _buscar(s, Contrato, id_, "Contrato")
    _nao_automatico(contrato)
    s.execute(delete(Insight).where(Insight.contrato_id == id_))
    s.execute(delete(Servico).where(Servico.contrato_id == id_))
    s.delete(contrato)
    s.flush()
    cliente = s.get(Cliente, contrato.cliente_id) if contrato.cliente_id else None
    if cliente is not None:
        recalcular_estimado(s, cliente)  # se era o último à mão, a estimativa volta a valer


def adicionar_servico(s, contrato_id: int, dados: dict) -> int:
    contrato = _buscar(s, Contrato, contrato_id, "Contrato")
    categoria, nome = limpeza.limpar_texto(dados.get("categoria")), limpeza.limpar_texto(dados.get("nome"))
    if not categoria or not nome:
        raise Recusado(400, "Categoria e nome do serviço são obrigatórios.")
    servico = Servico(categoria=categoria, nome=nome, descricao=limpeza.limpar_texto(dados.get("descricao")) or "",
                      cliente_id=contrato.cliente_id, contrato_id=contrato.id)
    s.add(servico)
    s.flush()
    return servico.id


def excluir_servico(s, id_: int):
    s.delete(_buscar(s, Servico, id_, "Serviço"))


# ---------------------------------------------------------------------------
# Atendimentos
# ---------------------------------------------------------------------------

def registrar_atendimento(s, cliente_id: int, dados: dict) -> int:
    _buscar(s, Cliente, cliente_id, "Cliente")
    resumo = (dados.get("resumo") or "").strip()
    if not resumo:
        raise Recusado(400, "Escreva o que foi conversado.")
    if len(resumo) > 1000:
        raise Recusado(400, "O resumo passou de 1.000 caracteres.")
    proximo = limpeza.limpar_texto(dados.get("proximoPasso"))
    if proximo and len(proximo) > 255:
        raise Recusado(400, "O próximo passo passou de 255 caracteres.")
    autor = limpeza.limpar_texto(dados.get("autor")) or "consultor"
    atendimento = Atendimento(cliente_id=cliente_id, autor=autor[:255], resumo=resumo, proximo_passo=proximo,
                              retorno_em=limpeza.normalizar_data(dados.get("retornoEm")), data=date.today())
    s.add(atendimento)
    s.flush()
    return atendimento.id


def marcar_retorno(s, id_: int, feito: bool):
    _buscar(s, Atendimento, id_, "Atendimento").retorno_feito = bool(feito)


def excluir_atendimento(s, id_: int):
    s.delete(_buscar(s, Atendimento, id_, "Atendimento"))


# ---------------------------------------------------------------------------
# Necessidades, preços e consultores
# ---------------------------------------------------------------------------

PORTES = {"pequeno", "medio", "grande"}
IMPORTANCIAS = {"essencial", "recomendado"}


def _dados_necessidade(d: dict) -> dict:
    campos = {c: limpeza.limpar_texto(d.get(c)) for c in ("nome", "segmento", "atendidaPor", "motivo", "pergunta")}
    if not all(campos.values()):
        raise Recusado(400, "Preencha nome, segmento, serviços, motivo e pergunta.")
    if d.get("porteMinimo") not in PORTES:
        raise Recusado(400, "Porte inválido: use pequeno, medio ou grande.")
    if d.get("importancia") not in IMPORTANCIAS:
        raise Recusado(400, "Importância inválida: use essencial ou recomendado.")
    if len(campos["motivo"]) > 500 or len(campos["pergunta"]) > 300:
        raise Recusado(400, "Motivo até 500 caracteres e pergunta até 300.")
    return {"nome": campos["nome"], "segmento": campos["segmento"], "porte_minimo": d["porteMinimo"],
            "importancia": d["importancia"], "atendida_por": campos["atendidaPor"], "motivo": campos["motivo"],
            "pergunta": campos["pergunta"]}


def criar_necessidade(s, dados: dict) -> int:
    necessidade = Necessidade(**_dados_necessidade(dados), referencia_inicial=False)
    s.add(necessidade)
    s.flush()
    return necessidade.id


def atualizar_necessidade(s, id_: int, dados: dict):
    necessidade = _buscar(s, Necessidade, id_, "Necessidade")
    for campo, valor in _dados_necessidade(dados).items():
        setattr(necessidade, campo, valor)
    necessidade.referencia_inicial = False  # editada: agora é da empresa


def excluir_necessidade(s, id_: int):
    s.execute(delete(Necessidade).where(Necessidade.id == id_))


def salvar_precos(s, precos: list[dict]):
    """Grava os preços e recalcula a receita estimada da carteira inteira. valorMensal None = tirar o preço."""
    for p in precos:
        nome = limpeza.limpar_texto(p.get("nome"))
        valor = p.get("valorMensal")
        if not nome:
            raise Recusado(400, "Serviço sem nome.")
        if valor is not None and valor < 0:
            raise Recusado(400, f"O preço de {nome} não pode ser negativo.")
        atual = s.scalar(select(PrecoServico).where(func.lower(PrecoServico.nome) == nome.lower()))
        if valor is None:
            if atual is not None:
                s.delete(atual)
        elif atual is None:
            s.add(PrecoServico(nome=nome, valor_mensal=valor, exemplo=False))
        elif atual.valor_mensal != valor:
            atual.valor_mensal, atual.exemplo = valor, False  # preço editado deixa de ser de exemplo
    s.flush()
    recalcular_todos(s)


def criar_consultor(s, nome: str) -> int:
    nome = limpeza.padronizar_nome(nome)
    if not nome:
        raise Recusado(400, "Informe o nome do consultor.")
    # A planilha liga cliente a consultor PELO NOME: dois com o mesmo nome deixariam a ligação ambígua.
    if s.scalar(select(Consultor).where(func.lower(Consultor.nome) == nome.lower())) is not None:
        raise Recusado(409, "Já existe um consultor com esse nome.")
    consultor = Consultor(nome=nome, area=0)
    s.add(consultor)
    s.flush()
    return consultor.id
