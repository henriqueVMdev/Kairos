import { defineStore } from 'pinia'
import { painelService } from '../services/painelService.js'

// STATE: o resumo que vem do GET /api/painel, mais o estado da requisição.
export const usePainelStore = defineStore('painel', {
  state: () => ({
    dados: null,
    // Retornos combinados nos atendimentos: atrasados e dos próximos 7 dias (GET /api/atendimentos/retornos).
    retornos: [],
    // Todos os envios de planilha (para escolher o recorte do painel).
    envios: [],
    carregando: false,
    erro: '',
  }),

  getters: {
    vazio: (state) => state.dados?.clientes.total === 0,
  },

  actions: {
    // envioId: o painel só com os clientes daquela planilha. Sem ele, a carteira inteira.
    async carregar(envioId) {
      this.carregando = true
      this.erro = ''
      try {
        // Tudo ao mesmo tempo. Os retornos e a lista de envios falharem não pode esconder o painel: catch próprio.
        // Os retornos combinados são da carteira toda, então não valem no painel de uma planilha.
        const [dados, retornos, envios] = await Promise.all([
          painelService.painel(envioId),
          envioId ? [] : painelService.retornos().catch(() => []),
          painelService.envios().catch(() => []),
        ])
        this.dados = dados
        this.retornos = retornos
        this.envios = envios
      } catch (e) {
        this.erro = e.message
      } finally {
        this.carregando = false
      }
    },

    // O retorno aconteceu: sai da lista. Erro sobe para a tela mostrar.
    async marcarRetornoFeito(id) {
      await painelService.marcarRetorno(id)
      this.retornos = this.retornos.filter((r) => r.id !== id)
    },
  },
})
