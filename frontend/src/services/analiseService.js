// Inteligência: sinais, séries no tempo, previsões, estatísticas da carteira e simulação de cenários.
// Quem calcula tudo isso é o Python; o front pede ao backend, que repassa ou lê o que o Python gravou.
import { http } from './http.js'

export const analiseService = {
  insights: () => http.get('/insights'),
  recalcular: () => http.post('/insights/recalcular'),
  series: () => http.get('/fotografias/mensal'),
  previsoes: () => http.get('/previsoes'),
  estatisticas: () => http.get('/analise/estatisticas'),
  monteCarlo: (premissas, segmento, meta) => http.post('/cenarios/monte-carlo', { premissas, segmento, meta }),
}
