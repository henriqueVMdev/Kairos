// Junta o histórico (GET /api/fotografias/mensal) e as previsões (GET /api/previsoes) de UMA série,
// no formato que os gráficos de linha usam. Conta pura, sem API: testada em scripts/check-series.mjs.

export const NOMES_METODO = { linear: 'Regressão linear', holt: 'Holt', holt_winters: 'Holt-Winters' }

const MESES_CURTOS = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez']

// "2026-11" -> "nov/26"
export function nomeMes(mes) {
  const [ano, m] = mes.split('-')
  return `${MESES_CURTOS[Number(m) - 1]}/${ano.slice(2)}`
}

// Resultado:
// {
//   historico: [{ mes, valor, exemplo }],          // do mais antigo ao mais recente
//   metodos:   [{ metodo, nome, erro, principal,   // principal primeiro, depois do menor erro ao maior
//                 pontos: [{ mes, valor, inferior, superior }] }],
// }
// null quando a série não existe.
export function montarSerie(series, previsoes, { recorte, chave = '', metrica }) {
  const serie = series.find((s) => s.recorte === recorte && s.chave === chave && s.metrica === metrica)
  if (!serie) return null

  const porMetodo = new Map()
  for (const p of previsoes) {
    if (p.recorte !== recorte || p.chave !== chave || p.metrica !== metrica) continue
    if (!porMetodo.has(p.metodo)) {
      porMetodo.set(p.metodo, { metodo: p.metodo, nome: NOMES_METODO[p.metodo] ?? p.metodo, erro: p.erro, principal: p.principal, pontos: [] })
    }
    porMetodo.get(p.metodo).pontos.push({ mes: p.mes, valor: p.valor, inferior: p.inferior, superior: p.superior })
  }
  const metodos = [...porMetodo.values()]
  for (const m of metodos) m.pontos.sort((a, b) => a.mes.localeCompare(b.mes))
  // Principal primeiro; depois, do menor erro ao maior (sem erro calculado vai para o fim).
  metodos.sort((a, b) => b.principal - a.principal || (a.erro ?? Infinity) - (b.erro ?? Infinity))

  return { historico: serie.pontos, metodos }
}

// Todos os meses que aparecem nas linhas (histórico + previsões), em ordem: o eixo X do gráfico.
export function mesesDoGrafico(linhas) {
  const meses = new Set()
  for (const l of linhas) {
    for (const p of l.historico) meses.add(p.mes)
    for (const m of l.metodos) for (const p of m.pontos) meses.add(p.mes)
  }
  return [...meses].sort()
}

// Último mês do histórico que é de demonstração (para a legenda avisar), ou null.
export function ultimoMesExemplo(historico) {
  const exemplos = historico.filter((p) => p.exemplo)
  return exemplos.length ? exemplos[exemplos.length - 1].mes : null
}
