import { defineStore } from 'pinia'
import { api, CHAVE_SESSAO, lerSessao } from '../lib/api.js'

export const useAuthStore = defineStore('auth', {
  // STATE = dados que ficam guardados enquanto a aplicação está em uso.
  // sessao = a resposta do POST /api/auth/login: { token, email, role, consultor }.
  // Também fica no localStorage para o login sobreviver a um F5.
  state: () => ({
    sessao: lerSessao(),
  }),

  // GETTERS = valores calculados a partir do state.
  getters: {
    logado: (state) => Boolean(state.sessao?.token),
    nomeExibicao: (state) => state.sessao?.consultor || state.sessao?.email || 'Usuário',
    // CLIENTE só consulta; o backend recusa as edições com 403 de qualquer jeito.
    podeEditar: (state) => state.sessao?.role === 'CONSULTOR',
  },

  // ACTIONS = ações que alteram o state.
  actions: {
    // Confere e-mail e senha no backend. Se estiverem errados, a api() lança o erro
    // com a mensagem do backend ("E-mail ou senha incorretos...") e a tela de login mostra.
    async login(email, senha) {
      const sessao = await api('/auth/login', { method: 'POST', body: { email, senha } })
      this.sessao = sessao
      localStorage.setItem(CHAVE_SESSAO, JSON.stringify(sessao))
    },

    // O JWT não fica guardado no servidor (STATELESS no SecurityConfig): sair é só esquecer o token.
    logout() {
      this.sessao = null
      localStorage.removeItem(CHAVE_SESSAO)
    },
  },
})
