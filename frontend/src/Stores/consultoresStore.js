import { defineStore } from 'pinia'
import { api } from '../lib/api.js'

// STATE: a tabela da tela /consultores (GET /api/consultores/resumo).
export const useConsultoresStore = defineStore('consultores', {
  state: () => ({
    lista: null,
    carregando: false,
    erro: '',
  }),

  getters: {
    semAcesso: (state) => (state.lista ?? []).filter((c) => !c.login).length,
  },

  actions: {
    async carregar() {
      this.carregando = true
      this.erro = ''
      try {
        this.lista = await api('/consultores/resumo')
      } catch (e) {
        this.erro = e.message
      } finally {
        this.carregando = false
      }
    },

    // POST /api/consultores. Erros (nome vazio, nome repetido) sobem para a tela mostrar no formulário.
    async criarConsultor(nome) {
      await api('/consultores', { method: 'POST', body: { nome } })
      await this.carregar()
    },

    // POST /api/auth/cadastro: cria o login do consultor, já ligado a ele (consultorId).
    async criarAcesso(consultorId, email, senha) {
      await api('/auth/cadastro', { method: 'POST', body: { email, senha, role: 'CONSULTOR', consultorId } })
      await this.carregar()
    },
  },
})
