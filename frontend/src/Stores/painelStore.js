import { defineStore } from 'pinia'
import { api } from '../lib/api.js'

// STATE: o resumo que vem do GET /api/painel, mais o estado da requisição.
export const usePainelStore = defineStore('painel', {
  state: () => ({
    dados: null,
    // Retornos combinados nos atendimentos: atrasados e dos próximos 7 dias (GET /api/atendimentos/retornos).
    retornos: [],
    carregando: false,
    erro: '',
  }),

  getters: {
    vazio: (state) => state.dados?.clientes.total === 0,
  },

  actions: {
    async carregar() {
      this.carregando = true
      this.erro = ''
      try {
        // Os dois ao mesmo tempo. Os retornos falharem não pode esconder o painel: catch próprio, vira lista vazia.
        const [dados, retornos] = await Promise.all([
          api('/painel'),
          api('/atendimentos/retornos').catch(() => []),
        ])
        this.dados = dados
        this.retornos = retornos
      } catch (e) {
        this.erro = e.message
      } finally {
        this.carregando = false
      }
    },

    // O retorno aconteceu: sai da lista. Erro sobe para a tela mostrar.
    async marcarRetornoFeito(id) {
      await api(`/atendimentos/${id}/retorno`, { method: 'PATCH', body: { feito: true } })
      this.retornos = this.retornos.filter((r) => r.id !== id)
    },
  },
})
