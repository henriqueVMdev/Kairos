import { defineStore } from 'pinia'
import { authService } from '../services/authService.js'
import { CHAVE_SESSAO, lerSessao } from '../services/http.js'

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
    // Confere e-mail e senha no backend. Se estiverem errados, o http.js lança o erro
    // com a mensagem do backend ("E-mail ou senha incorretos...") e a tela de login mostra.
    async login(email, senha) {
      const sessao = await authService.login(email, senha)
      this.sessao = sessao
      localStorage.setItem(CHAVE_SESSAO, JSON.stringify(sessao))
    },

    // Cria a conta (sempre CONSULTOR) e já entra: o backend devolve a mesma sessão do login.
    async registrar(nome, email, senha) {
      const sessao = await authService.registrar(nome, email, senha)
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
