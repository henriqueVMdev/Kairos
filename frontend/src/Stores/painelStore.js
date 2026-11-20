import { defineStore } from 'pinia'
import { api } from '../lib/api.js'

// STATE: o resumo que vem do GET /api/painel, mais o estado da requisição.
export const usePainelStore = defineStore('painel', {
  state: () => ({
    dados: null,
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
        this.dados = await api('/painel')
      } catch (e) {
        this.erro = e.message
      } finally {
        this.carregando = false
      }
    },
  },
})
