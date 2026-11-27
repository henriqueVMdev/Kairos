import { defineStore } from 'pinia'
import { precosService } from '../services/precosService.js'

// STATE: a tabela de preços dos serviços (GET /api/precos) da tela /precos.
// Os preços servem para estimar a receita de quem veio da planilha sem "Valor mensal".
export const usePrecosStore = defineStore('precos', {
  state: () => ({
    lista: null,
    carregando: false,
    erro: '',
  }),

  getters: {
    semPreco: (state) => (state.lista ?? []).filter((p) => p.valorMensal == null).length,
    deExemplo: (state) => (state.lista ?? []).filter((p) => p.exemplo).length,
  },

  actions: {
    async carregar() {
      this.carregando = true
      this.erro = ''
      try {
        this.lista = await precosService.listar()
      } catch (e) {
        this.erro = e.message
      } finally {
        this.carregando = false
      }
    },

    // PUT /api/precos: só os preços que mudaram. O backend recalcula a receita estimada da carteira
    // e devolve a tabela atualizada.
    async salvar(alterados) {
      this.lista = await precosService.salvar(alterados)
    },
  },
})
