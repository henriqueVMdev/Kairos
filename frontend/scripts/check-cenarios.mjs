// Confere as contas da simulação de cenários (src/lib/cenarios.js):
//   node scripts/check-cenarios.mjs   (imprime "ok" se tudo passar)
import assert from 'node:assert'
import { montarBase, simular, trajetoria } from '../src/lib/cenarios.js'

// Carteira pequena, fácil de conferir de cabeça.
const clientes = [
  { id: 1, nivel: 'A' }, // 1 contrato ativo de 10.000
  { id: 2, nivel: 'B' }, // 1 ativo de 4.000 + 1 pendente de 3.000
  { id: 3, nivel: 'B' }, // sem contrato
  { id: 4, nivel: 'C' }, // 1 ativo de 1.000
  { id: 5, nivel: 'C' }, // 1 encerrado (não conta)
]
const contratos = [
  { clienteId: 1, valor: 10000, status: 1 },
  { clienteId: 2, valor: 4000, status: 1 },
  { clienteId: 2, valor: 3000, status: 0 },
  { clienteId: 4, valor: 1000, status: 1 },
  { clienteId: 5, valor: 9999, status: 2 },
  { clienteId: 99, valor: 5000, status: 1 }, // de cliente fora do recorte: ignorado
]

const base = montarBase(clientes, contratos)
assert.deepStrictEqual(base.porNivel, { A: 1, B: 2, C: 2 })
assert.deepStrictEqual(base.valorMedioNivel, { A: 10000, B: 2000, C: 500 })
assert.deepStrictEqual(base.ativos, { quantidade: 3, valor: 15000 })
assert.deepStrictEqual(base.pendentes, { quantidade: 1, valor: 3000 })
assert.strictEqual(base.ticketMedio, 5000)
assert.strictEqual(base.semContratoAtivo, 2) // clientes 3 e 5

// Sem premissas = nada muda.
const igual = simular(base, {})
assert.deepStrictEqual(igual.porNivel, base.porNivel)
assert.deepStrictEqual(igual.ativos, base.ativos)
assert.strictEqual(igual.variacao, 0)

// 50% dos C sobem (1 cliente: +1.500), 50% dos B sobem (1 cliente: +8.000),
// todos os pendentes fecham (+3.000), metade dos parados fecha contrato (1 × 5.000),
// perde 34% dos 3 ativos = 1 contrato × ticket médio (−5.000).
const r = simular(base, { cParaB: 0.5, bParaA: 0.5, pendentes: 1, ativar: 0.5, perda: 0.34 })
assert.deepStrictEqual(r.porNivel, { A: 2, B: 2, C: 1 })
assert.deepStrictEqual(r.quantidades, { cParaB: 1, bParaA: 1, pendentes: 1, ativar: 1, perda: 1 })
assert.deepStrictEqual(
  r.efeitos.map((e) => [e.chave, e.quantidade, e.valor]),
  [['nivel', 2, 9500], ['pendentes', 1, 3000], ['ativar', 1, 5000], ['perda', 1, -5000]]
)
assert.strictEqual(r.variacao, 12500)
assert.deepStrictEqual(r.ativos, { quantidade: 4, valor: 27500 }) // 3 + 1 fechado + 1 novo − 1 perdido

// 10% de 3 contratos arredonda para 0: nenhum dinheiro some sem contrato sumir junto.
assert.strictEqual(simular(base, { perda: 0.1 }).variacao, 0)

// Perda total não deixa valor negativo.
assert.strictEqual(simular(base, { perda: 1 }).ativos.valor, 0)

// Trajetória: o efeito entra aos poucos (1/3, 2/3, 3/3 em 3 meses) e nunca fica negativa.
assert.deepStrictEqual(trajetoria([100, 100, 100], 30), [110, 120, 130])
assert.deepStrictEqual(trajetoria([10, 10], -40), [0, 0])

console.log('ok')
