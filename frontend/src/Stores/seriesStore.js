import { defineStore } from 'pinia'
import { analiseService } from '../services/analiseService.js'
import { montarSerie } from '../lib/series.js'

// STATE: o histórico mensal (GET /api/fotografias/mensal) e as previsões (GET /api/previsoes).
// Uma store só para o Painel e a Inteligência: os dois mostram as mesmas séries.
export const useSeriesStore = defineStore('series', {
  state: () => ({
    series: null,
    previsoes: null,
    carregando: false,
    erro: '',
  }),

  getters: {
    carregado: (state) => Boolean(state.series && state.previsoes),

    // Uso: store.serie({ recorte: 'carteira', metrica: 'receita_ativa' }) -> { historico, metodos } ou null
    serie: (state) => (filtro) => (state.series ? montarSerie(state.series, state.previsoes ?? [], filtro) : null),

    // Segmentos que têm histórico de receita, em ordem alfabética.
    segmentos: (state) =>
      (state.series ?? [])
        .filter((s) => s.recorte === 'segmento' && s.metrica === 'receita_ativa')
        .map((s) => s.chave)
        .sort((a, b) => a.localeCompare(b, 'pt-BR')),
  },

  actions: {
    // forcar = true depois de um recálculo (as previsões mudaram).
    async carregar({ forcar = false } = {}) {
      if (this.carregado && !forcar) return
      this.carregando = true
      this.erro = ''
      try {
        const [series, previsoes] = await Promise.all([analiseService.series(), analiseService.previsoes()])
        this.series = series
        this.previsoes = previsoes
      } catch (e) {
        this.erro = e.message
      } finally {
        this.carregando = false
      }
    },
  },
})
