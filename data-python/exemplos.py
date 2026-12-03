"""Dados de DEMONSTRAÇÃO e referência inicial, criados quando o serviço sobe com o banco vazio.

  popular_exemplos()     10 clientes, contratos e serviços de exemplo (só com KAIROS_DADOS_EXEMPLO=true);
  remover_exemplos()     com KAIROS_DADOS_EXEMPLO=false (o padrão) tira do banco o que sobrou de exemplo;
  popular_precos()       preços de referência dos serviços (marcados como exemplo; sempre, se a tabela estiver vazia);
  popular_historico()    27 meses de fotografias inventadas, para gráficos e previsões terem o que mostrar;
  popular_necessidades() a referência inicial de necessidades por segmento e porte (sempre, se a tabela estiver vazia).

Como reconhecer o que é exemplo: e-mail terminado em "@exemplo.kairos", nome terminando em "(exemplo)",
preço e fotografia com exemplo = true. O painel avisa enquanto houver clientes de exemplo.
"""

import math
import unicodedata
from datetime import date, timedelta

import numpy as np
import pandas as pd
from sqlalchemy import delete, func, select

import banco
import carteira
import config
import fotografia
from banco import Cliente, Consultor, Contrato, Fotografia, Necessidade, PrecoServico, Servico

DOMINIO_EXEMPLO = "@exemplo.kairos"

PRECOS_EXEMPLO = {
    "Link dedicado": 1800.0, "Internet banda larga": 300.0, "Telefonia IP": 450.0, "Wi-Fi corporativo": 350.0,
    "Firewall gerenciado": 900.0, "Data center": 2500.0, "Rastreamento de frota": 600.0,
}

# código, consultor, nome, segmento, nível, faixa, serviços da planilha.
# Escolhidos para cada regra de insights.py achar um caso.
CLIENTES_EXEMPLO = [
    ("1001", "Ana Ribeiro", "Metalúrgica Souza", "Indústria", "A", "360 mil a 4,8 milhões", ["Link dedicado", "Telefonia IP"]),
    ("1002", "Bruno Costa", "Mercado Bom Preço", "Comércio", "B", "360 mil a 4,8 milhões", ["Link dedicado", "Wi-Fi corporativo"]),
    ("1003", "Bruno Costa", "Padaria Central", "Comércio", "C", "Até 360 mil", ["Internet banda larga"]),
    ("1004", "Carla Mendes", "Clínica Vida", "Serviços", "B", "360 mil a 4,8 milhões", ["Link dedicado", "Firewall gerenciado", "Telefonia IP"]),
    ("1005", "Ana Ribeiro", "Construtora Horizonte", "Indústria", "A", "Acima de 30 milhões", ["Link dedicado", "Firewall gerenciado", "Data center"]),
    ("1006", "Ana Ribeiro", "Usinagem Prado", "Indústria", "B", "360 mil a 4,8 milhões", ["Link dedicado"]),
    ("1007", "Carla Mendes", "Fundição Real", "Indústria", "C", "4,8 a 30 milhões", ["Internet banda larga", "Telefonia IP"]),
    ("1008", "Carla Mendes", "Transportes Lima", "Serviços", "A", "360 mil a 4,8 milhões", ["Link dedicado", "Rastreamento de frota"]),
    ("1009", "Bruno Costa", "Escola Saber", "Serviços", "C", "Até 360 mil", ["Internet banda larga", "Wi-Fi corporativo"]),
    ("1010", "Ana Ribeiro", "Aço Forte", "Indústria", "B", "360 mil a 4,8 milhões", ["Link dedicado", "Telefonia IP"]),
]

# código do cliente, valor, status, dias atrás, serviço do contrato (categoria, nome) ou None
CONTRATOS_EXEMPLO = [
    ("1001", 12000, Contrato.ATIVO, 180, ("Consultoria", "Projeto de rede")),
    ("1002", 4800, Contrato.ATIVO, 90, None),
    ("1003", 1500, Contrato.ENCERRADO, 400, None),
    ("1004", 9000, Contrato.PENDENTE, 45, ("Instalação", "Cabeamento estruturado")),
    ("1005", 38000, Contrato.ATIVO, 60, ("Consultoria", "Plano de contingência")),
    ("1005", 15000, Contrato.PENDENTE, 10, None),
    ("1006", 16000, Contrato.ATIVO, 120, None),
    ("1007", 8000, Contrato.ATIVO, 200, None),
    ("1008", 6000, Contrato.ENCERRADO, 300, None),
    ("1009", 2500, Contrato.PENDENTE, 5, None),
    ("1010", 7000, Contrato.ATIVO, 150, None),
]


def _email(nome: str) -> str:
    """'Metalúrgica Souza' -> 'metalurgica.souza@exemplo.kairos'."""
    sem_acento = "".join(c for c in unicodedata.normalize("NFD", nome) if unicodedata.category(c) != "Mn")
    return sem_acento.lower().replace(" ", ".") + DOMINIO_EXEMPLO


def popular_exemplos():
    with banco.sessao() as s:
        if s.scalar(select(func.count()).select_from(Cliente)):
            return  # nunca mistura exemplo com dados reais
        hoje = date.today()
        consultores, por_codigo = {}, {}
        for codigo, consultor, nome, segmento, nivel, faixa, servicos in CLIENTES_EXEMPLO:
            cliente = Cliente(codigo=codigo, nome=f"{nome} (exemplo)", segmento=segmento, nivel=nivel,
                              faixa_faturamento=faixa, faixa_ordem=carteira.limpeza.faixa_referencia(faixa),
                              email=_email(nome), data_cadastro=hoje,
                              consultor=carteira._consultor_por_nome(s, consultor, consultores))
            s.add(cliente)
            s.flush()
            s.add_all(Servico(categoria=sv, nome=sv, descricao="", cliente_id=cliente.id) for sv in servicos)
            por_codigo[codigo] = cliente
        for codigo, valor, status, dias, servico in CONTRATOS_EXEMPLO:
            contrato = Contrato(cliente_id=por_codigo[codigo].id, valor=valor, status=status,
                                data_inicio=hoje - timedelta(days=dias))
            s.add(contrato)
            s.flush()
            if servico:
                s.add(Servico(categoria=servico[0], nome=servico[1], descricao="Serviço de exemplo",
                              cliente_id=contrato.cliente_id, contrato_id=contrato.id))


def popular_precos():
    with banco.sessao() as s:
        if not s.scalar(select(func.count()).select_from(PrecoServico)):
            s.add_all(PrecoServico(nome=n, valor_mensal=v, exemplo=True) for n, v in PRECOS_EXEMPLO.items())


# ---------------------------------------------------------------------------
# Histórico de demonstração (27 meses), inventado de trás para frente a partir da carteira de hoje:
#   tendência:     a carteira cresce ~2% ao mês (N meses atrás valia hoje / 1,02^N);
#   sazonalidade:  dezembro e janeiro mais fracos (festas e férias);
#   ruído:         ±3% sorteado, para a curva não ficar lisa demais;
#   queda:         o 2º segmento em receita caiu ~10% ao mês nos últimos 4 meses (para o sinal de tendência).
# 27 = 24 meses para o Holt-Winters aprender a sazonalidade + 3 meses do teste que escolhe o método.
# ---------------------------------------------------------------------------

MESES = 27
CRESCIMENTO_MENSAL = 0.02
MESES_DE_QUEDA = 4
QUEDA_MENSAL = 0.10


def _sazonalidade(mes: pd.Period) -> float:
    return {12: 0.94, 1: 0.95}.get(mes.month, 1.0)


def _tendencia(recorte, chave, m, em_queda, segmento_do_cliente) -> float:
    caiu = (recorte == fotografia.SEGMENTO and chave == em_queda) or (
        recorte == fotografia.CLIENTE and em_queda is not None and segmento_do_cliente.get(chave) == em_queda)
    if not caiu:
        return (1 + CRESCIMENTO_MENSAL) ** -m
    meses_queda = min(m, MESES_DE_QUEDA)
    return (1 - QUEDA_MENSAL) ** -meses_queda * (1 + CRESCIMENTO_MENSAL) ** -(m - meses_queda)


def popular_historico():
    """Monta (ou remonta) os 27 meses de histórico de demonstração a partir da carteira de hoje.

    Vale para a carteira real também: o histórico por cliente só existe para os clientes de exemplo, mas a carteira, os
    segmentos, os níveis e os consultores ganham a série inventada (marcada como exemplo). Remonta tudo a cada chamada,
    então acompanha o tamanho atual da carteira.
    """
    clientes = banco.ler("SELECT id, segmento, email FROM clientes")
    if clientes.empty:
        return
    exemplo = clientes[clientes["email"].fillna("").str.endswith(DOMINIO_EXEMPLO)]
    atual = pd.Period(date.today(), freq="M")
    hoje = fotografia.calcular(date.today())
    ids_exemplo = set(exemplo["id"].astype(str))
    receita_segmento = sorted(((v, k[1]) for k, v in hoje.items()
                               if k[0] == fotografia.SEGMENTO and k[2] == "receita_ativa"), reverse=True)
    em_queda = receita_segmento[min(1, len(receita_segmento) - 1)][1] if receita_segmento else None
    segmento_do_cliente = dict(zip(clientes["id"].astype(str), clientes["segmento"]))
    aleatorio = np.random.default_rng(42)  # semente fixa: a mesma "invenção" sempre que o banco é recriado

    novas = []
    for m in range(1, MESES + 1):
        mes = atual - m
        sazonal = _sazonalidade(mes) / _sazonalidade(atual)
        for (recorte, chave, metrica), base in hoje.items():
            if recorte == fotografia.CLIENTE and chave not in ids_exemplo:
                continue  # cliente real não ganha histórico inventado
            tendencia = _tendencia(recorte, chave, m, em_queda, segmento_do_cliente)
            if metrica == "novos_contratos":
                # Contagem de eventos do mês: oscila mais (±√média, como numa distribuição de Poisson).
                ativos = hoje.get((recorte, chave, "contratos_ativos"), 0.0)
                media = max(ativos / 3, 1 if recorte == fotografia.CARTEIRA else 0) * tendencia * sazonal
                valor = media + aleatorio.standard_normal() * math.sqrt(media)
            else:
                valor = base * tendencia * sazonal * (1 + aleatorio.standard_normal() * 0.03)
            valor = max(0, round(valor)) if metrica != "receita_ativa" else max(0, round(valor, 2))
            novas.append(Fotografia(data=mes.end_time.date(), recorte=recorte, chave=chave, metrica=metrica,
                                    valor=float(valor), exemplo=True))
    with banco.sessao() as s:
        s.execute(delete(Fotografia).where(Fotografia.exemplo.is_(True)))
        s.add_all(novas)


# ---------------------------------------------------------------------------
# Referência inicial de necessidades (base do briefing). O consultor ajusta na tela /necessidades.
# ---------------------------------------------------------------------------

NECESSIDADES = [
    ("Conectividade principal", "*", "pequeno", "essencial", "Link dedicado; Internet banda larga",
     "Sem internet o negócio para: vendas, sistemas, pagamentos e atendimento dependem dela.",
     "Quanto tempo a operação aguenta sem internet hoje?"),
    ("Link de alta disponibilidade", "*", "medio", "essencial", "Link dedicado",
     "Uma empresa desse porte não pode depender de banda larga compartilhada: o link dedicado tem banda garantida e prazo de reparo em contrato.",
     "Já tiveram uma queda de internet que parou o trabalho? Quanto custou?"),
    ("Segurança da rede", "*", "pequeno", "recomendado", "Firewall gerenciado",
     "Ataques de sequestro de dados (ransomware) atingem empresas de todos os tamanhos; sem firewall, a rede fica exposta.",
     "Quem cuida hoje da segurança da rede e dos acessos?"),
    ("Segurança da rede (porte médio)", "*", "medio", "essencial", "Firewall gerenciado",
     "Com mais gente, mais sistemas e mais dados, uma invasão para a empresa inteira e pode expor dados de clientes.",
     "Se um computador fosse invadido hoje, o que a empresa perderia?"),
    ("Comunicação de voz", "*", "pequeno", "recomendado", "Telefonia IP",
     "Telefonia IP reduz o custo das ligações e liga ramais de várias unidades como se fossem um só lugar.",
     "Como os clientes falam com a empresa hoje, e quanto custa a conta de telefone?"),
    ("Backup e continuidade da produção", "Indústria", "medio", "essencial", "Data center",
     "Sistemas de produção e ERP parados param a fábrica; cópia em data center garante a retomada em horas, não em dias.",
     "Onde ficam os servidores e as cópias de segurança? Já testaram restaurar?"),
    ("Wi-Fi no chão de fábrica", "Indústria", "medio", "recomendado", "Wi-Fi corporativo",
     "Coletores, tablets e sensores na produção precisam de Wi-Fi estável em toda a área, não só no escritório.",
     "A rede sem fio chega bem em toda a área de produção?"),
    ("Wi-Fi para loja e equipe", "Comércio", "pequeno", "recomendado", "Wi-Fi corporativo",
     "No varejo, Wi-Fi estável sustenta maquininhas, estoque e atendimento no salão; separado do Wi-Fi dos clientes.",
     "As maquininhas e o caixa usam a mesma rede que os clientes?"),
    ("Conexão de pagamentos sem queda", "Comércio", "medio", "essencial", "Link dedicado",
     "Em loja de porte médio, cada minuto sem conexão é venda perdida no caixa.",
     "O que acontece no caixa quando a internet cai?"),
    ("Proteção de dados pessoais (LGPD)", "Serviços", "pequeno", "essencial", "Firewall gerenciado",
     "Clínicas, escolas e escritórios guardam dados pessoais; a LGPD exige proteção, e um vazamento gera multa e perda de confiança.",
     "Onde ficam os dados de clientes, pacientes ou alunos, e quem tem acesso?"),
    ("Backup em nuvem", "Serviços", "medio", "recomendado", "Data center",
     "Prontuários, contratos e cadastros perdidos não voltam; cópia fora da empresa protege contra falha, roubo e ransomware.",
     "Se o servidor quebrasse hoje, de quando seria a última cópia dos dados?"),
]


def popular_necessidades():
    with banco.sessao() as s:
        if not s.scalar(select(func.count()).select_from(Necessidade)):
            s.add_all(Necessidade(nome=n, segmento=seg, porte_minimo=p, importancia=i, atendida_por=a, motivo=mo,
                                  pergunta=pe, referencia_inicial=True) for n, seg, p, i, a, mo, pe in NECESSIDADES)


def remover_exemplos(manter_historico: bool = False) -> int:
    """Tira do banco o que é de demonstração: os clientes de exemplo (com contratos, serviços e sinais) e as
    fotografias de exemplo. Devolve quantos clientes saíram.

    Só mexe no que está marcado como exemplo (e-mail @exemplo.kairos, fotografia exemplo = true): clientes que
    vieram de planilha ficam. Roda com KAIROS_DADOS_EXEMPLO=false, para o painel só ter o que a planilha trouxe.
    manter_historico: não apaga as fotografias de exemplo (o histórico de demonstração, KAIROS_HISTORICO_DEMO).
    """
    with banco.sessao() as s:
        ids = list(s.scalars(select(Cliente.id).where(func.lower(Cliente.email).like(f"%{DOMINIO_EXEMPLO}"))))
        for id_ in ids:
            carteira.excluir_cliente(s, id_)
        if not manter_historico:
            s.execute(delete(Fotografia).where(Fotografia.exemplo.is_(True)))
    return len(ids)


def popular(dados_exemplo: bool) -> int:
    """Tudo o que roda na subida do serviço, na ordem certa. Devolve quantos clientes de exemplo foram removidos."""
    removidos = 0
    if dados_exemplo:
        popular_exemplos()
    else:
        removidos = remover_exemplos(manter_historico=config.HISTORICO_DEMO)
    popular_precos()  # referência de preços, como as necessidades: a planilha sem valor mensal precisa deles
    with banco.sessao() as s:
        carteira.recalcular_todos(s)  # preços ou clientes podem ter mudado com o serviço desligado
    if dados_exemplo or config.HISTORICO_DEMO:
        popular_historico()
    popular_necessidades()
    return removidos
