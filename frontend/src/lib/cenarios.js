// Simulação de cenários da carteira: "e se X% dos clientes C virassem B?".
//
// Tudo aqui é conta pura, sem chamar API nem gravar nada: recebe os dados de hoje e as premissas
// e devolve o "depois". Funções puras são fáceis de testar (scripts/check-cenarios.mjs) e
// rodam a cada movimento do controle deslizante sem esperar o servidor.
//
// O modelo é propositalmente simples, para ser explicável na tela:
//   - valor de um nível = valor médio em contratos ATIVOS por cliente daquele nível, hoje;
//   - subir de nível = o cliente passa a valer a média do nível novo;
//   - fechar pendentes = cada pendente que fecha entra com o valor médio dos pendentes;
//   - ativar quem não tem contrato = cada um ganha um contrato do valor médio (ticket médio) de hoje;
//   - perda = cada contrato perdido leva o ticket médio de hoje.
// O valor sai sempre da QUANTIDADE já arredondada: a tela nunca mostra "0 contratos" com dinheiro mudando.

export const NIVEIS = ['A', 'B', 'C']

const ATIVO = 1
const PENDENTE = 0

// Linha de base: a carteira como está hoje.
// clientes: GET /api/clientes/resumo   contratos: GET /api/contratos
export function montarBase(clientes, contratos) {
  const ids = new Set(clientes.map((c) => c.id))
  const doRecorte = contratos.filter((ct) => ids.has(ct.clienteId)) // só contratos dos clientes considerados
  const ativos = doRecorte.filter((ct) => ct.status === ATIVO)
  const pendentes = doRecorte.filter((ct) => ct.status === PENDENTE)

  const soma = (lista) => lista.reduce((total, ct) => total + ct.valor, 0)
  const valorAtivoPorCliente = new Map()
  for (const ct of ativos) valorAtivoPorCliente.set(ct.clienteId, (valorAtivoPorCliente.get(ct.clienteId) ?? 0) + ct.valor)

  const porNivel = {}
  const valorMedioNivel = {}
  for (const nivel of NIVEIS) {
    const doNivel = clientes.filter((c) => c.nivel === nivel)
    porNivel[nivel] = doNivel.length
    const valor = doNivel.reduce((total, c) => total + (valorAtivoPorCliente.get(c.id) ?? 0), 0)
    valorMedioNivel[nivel] = doNivel.length ? valor / doNivel.length : 0
  }

  return {
    clientes: clientes.length,
    porNivel,
    valorMedioNivel,
    ativos: { quantidade: ativos.length, valor: soma(ativos) },
    pendentes: { quantidade: pendentes.length, valor: soma(pendentes) },
    ticketMedio: ativos.length ? soma(ativos) / ativos.length : 0,
    semContratoAtivo: clientes.filter((c) => !valorAtivoPorCliente.has(c.id)).length,
  }
}

// premissas: frações de 0 a 1.
//   cParaB / bParaA: parte dos clientes C (ou B) que sobe um nível
//   pendentes: parte dos contratos pendentes que fecha
//   ativar: parte dos clientes sem contrato ativo que fecha um contrato
//   perda: parte do valor ativo que se perde (cancelamentos)
const media = ({ quantidade, valor }) => (quantidade ? valor / quantidade : 0)

export function simular(base, premissas) {
  const p = { cParaB: 0, bParaA: 0, pendentes: 0, ativar: 0, perda: 0, ...premissas }
  const v = base.valorMedioNivel

  // Contagens inteiras: não existe "meio cliente". As duas subidas usam os números de HOJE
  // (um cliente C promovido a B não sobe de novo para A no mesmo cenário).
  const cParaB = Math.round(base.porNivel.C * p.cParaB)
  const bParaA = Math.round(base.porNivel.B * p.bParaA)
  const fechados = Math.round(base.pendentes.quantidade * p.pendentes)
  const novos = Math.round(base.semContratoAtivo * p.ativar)
  const perdidos = Math.round(base.ativos.quantidade * p.perda)

  const efeitos = [
    { chave: 'nivel', rotulo: 'Clientes que sobem de nível', quantidade: cParaB + bParaA, valor: cParaB * (v.B - v.C) + bParaA * (v.A - v.B) },
    { chave: 'pendentes', rotulo: 'Pendentes que fecham', quantidade: fechados, valor: fechados * media(base.pendentes) },
    { chave: 'ativar', rotulo: 'Novos contratos em clientes parados', quantidade: novos, valor: novos * base.ticketMedio },
    { chave: 'perda', rotulo: 'Contratos perdidos', quantidade: perdidos, valor: -perdidos * base.ticketMedio },
  ]
  const variacao = efeitos.reduce((total, e) => total + e.valor, 0)

  return {
    porNivel: { A: base.porNivel.A + bParaA, B: base.porNivel.B - bParaA + cParaB, C: base.porNivel.C - cParaB },
    ativos: {
      quantidade: base.ativos.quantidade + fechados + novos - perdidos,
      valor: Math.max(0, base.ativos.valor + variacao),
    },
    variacao,
    efeitos,
    // Quanto cada % virou de fato (a tela mostra embaixo de cada controle).
    quantidades: { cParaB, bParaA, pendentes: fechados, ativar: novos, perda: perdidos },
  }
}

// Trajetória de 6 meses COM o cenário, sem sorteio (a linha que atualiza na hora na tela).
// base: os valores previstos sem mudanças (previsão principal), mês a mês.
// O efeito do cenário entra aos poucos e por igual: no mês h de n, h/n do efeito total.
// É a média do que o Monte Carlo sorteia (cada evento num mês qualquer, todos com a mesma chance).
export function trajetoria(base, variacao) {
  const n = base.length
  return base.map((valor, i) => Math.max(0, valor + (variacao * (i + 1)) / n))
}
