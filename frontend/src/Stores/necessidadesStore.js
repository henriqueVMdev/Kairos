import { defineStore } from 'pinia'
import { api } from '../lib/api.js'

// STATE: a referência de necessidades por segmento e porte (GET /api/necessidades) da tela /necessidades.
// É dela que o briefing da ficha do cliente tira "o que esse tipo de empresa precisa".
export const useNecessidadesStore = defineStore('necessidades', {
  state: () => ({
    lista: null,
    carregando: false,
    erro: '',
  }),

  getters: {
    // Quantas ainda são a referência inicial do Kairós (não foram revisadas pela empresa).
    iniciais: (state) => (state.lista ?? []).filter((n) => n.referenciaInicial).length,
  },

  actions: {
    async carregar() {
      this.carregando = true
      this.erro = ''
      try {
        this.lista = await api('/necessidades')
      } catch (e) {
        this.erro = e.message
      } finally {
        this.carregando = false
      }
    },

    // Criar (id null) ou editar. Erros sobem para a tela mostrar perto do formulário.
    async salvar(id, dados) {
      if (id == null) await api('/necessidades', { method: 'POST', body: dados })
      else await api(`/necessidades/${id}`, { method: 'PUT', body: dados })
      await this.carregar()
    },

    async excluir(id) {
      await api(`/necessidades/${id}`, { method: 'DELETE' })
      this.lista = this.lista.filter((n) => n.id !== id)
    },
  },
})
