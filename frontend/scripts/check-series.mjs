// Confere a montagem das séries dos gráficos de linha (src/lib/series.js):
//   node scripts/check-series.mjs   (imprime "ok" se tudo passar)
import assert from 'node:assert'
import { montarSerie, mesesDoGrafico, nomeMes, ultimoMesExemplo } from '../src/lib/series.js'

const series = [
  { recorte: 'carteira', chave: '', metrica: 'receita_ativa', pontos: [
    { mes: '2026-09', valor: 90, exemplo: true },
    { mes: '2026-10', valor: 95, exemplo: true },
    { mes: '2026-11', valor: 100, exemplo: false },
  ] },
  { recorte: 'segmento', chave: 'Comércio', metrica: 'receita_ativa', pontos: [{ mes: '2026-11', valor: 10, exemplo: false }] },
]
const p = (metodo, principal, erro, mes, valor) =>
  ({ recorte: 'carteira', chave: '', metrica: 'receita_ativa', metodo, principal, erro, mes, valor, inferior: valor - 5, superior: valor + 5 })
const previsoes = [
  p('linear', false, 4.1, '2027-01', 110), p('linear', false, 4.1, '2026-12', 105),   // fora de ordem de propósito
  p('holt', true, 1.5, '2026-12', 104), p('holt', true, 1.5, '2027-01', 108),
  p('holt_winters', false, null, '2026-12', 99),
  { ...p('linear', true, 2, '2026-12', 11), recorte: 'segmento', chave: 'Comércio' },  // outra série: ignorada
]

const r = montarSerie(series, previsoes, { recorte: 'carteira', metrica: 'receita_ativa' })
assert.deepStrictEqual(r.historico.map((h) => h.valor), [90, 95, 100])
// Principal primeiro, depois por erro; sem erro por último.
assert.deepStrictEqual(r.metodos.map((m) => [m.metodo, m.nome, m.principal]), [
  ['holt', 'Holt', true], ['linear', 'Regressão linear', false], ['holt_winters', 'Holt-Winters', false],
])
assert.deepStrictEqual(r.metodos[1].pontos.map((x) => x.mes), ['2026-12', '2027-01']) // ordenado por mês
assert.strictEqual(montarSerie(series, previsoes, { recorte: 'nivel', chave: 'A', metrica: 'receita_ativa' }), null)

assert.deepStrictEqual(mesesDoGrafico([r]), ['2026-09', '2026-10', '2026-11', '2026-12', '2027-01'])
assert.strictEqual(nomeMes('2026-11'), 'nov/26')
assert.strictEqual(ultimoMesExemplo(r.historico), '2026-10')
assert.strictEqual(ultimoMesExemplo([{ mes: '2026-11', valor: 1, exemplo: false }]), null)

console.log('ok')
