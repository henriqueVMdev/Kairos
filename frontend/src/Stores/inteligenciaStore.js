import { defineStore } from 'pinia'
import { analiseService } from '../services/analiseService.js'

// Quanto menor, mais grave: anomalias e riscos aparecem antes das oportunidades.
// Mesma ordem do PainelService.gravidade no backend.
export const GRAVIDADE = { anomalia: 0, risco: 1, oportunidade: 2 }

const normalizar = (texto) =>
  String(texto ?? '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()

// STATE: todos os sinais (GET /api/insights) e os filtros da tela /inteligencia.
export const useInteligenciaStore = defineStore('inteligencia', {
  state: () => ({
    lista: null,
    // GET /api/analise/estatisticas: média, mediana, desvio, amplitude, CV e quartis (calculados pelo Python).
    estatisticas: [],
    carregando: false,
    erro: '',
    filtros: { tipo: '', busca: '' },
    recalculo: { estado: 'parado', mensagem: '' }, // 'parado' | 'rodando' | 'feito' | 'erro'
  }),

  getters: {
    // { anomalia: 4, risco: 4, oportunidade: 2 }
    porTipo: (state) => {
      const contagem = { anomalia: 0, risco: 0, oportunidade: 0 }
      for (const i of state.lista ?? []) contagem[i.tipo] = (contagem[i.tipo] ?? 0) + 1
      return contagem
    },

    filtrados(state) {
      const busca = normalizar(state.filtros.busca)
      return (state.lista ?? [])
        .filter(
          (i) =>
            (!state.filtros.tipo || i.tipo === state.filtros.tipo) &&
            (!busca || normalizar(i.clienteNome).includes(busca) || normalizar(i.descricao).includes(busca))
        )
        // A API já manda do mais recente para o mais antigo; sort() mantém essa ordem dentro do mesmo tipo.
        .sort((a, b) => (GRAVIDADE[a.tipo] ?? 9) - (GRAVIDADE[b.tipo] ?? 9))
    },
  },

  actions: {
    async carregar() {
      this.carregando = true
      this.erro = ''
      try {
        this.lista = await analiseService.insights()
        this.estatisticas = await analiseService.estatisticas().catch(() => [])
      } catch (e) {
        this.erro = e.message
      } finally {
        this.carregando = false
      }
    },

    // POST /api/insights/recalcular: o backend roda o pipeline em Python e substitui os sinais.
    async recalcular() {
      this.recalculo = { estado: 'rodando', mensagem: '' }
      try {
        const { gravados } = await analiseService.recalcular()
        await this.carregar()
        this.recalculo = { estado: 'feito', mensagem: `Análise concluída: ${gravados} ${gravados === 1 ? 'sinal' : 'sinais'}.` }
      } catch (e) {
        this.recalculo = { estado: 'erro', mensagem: e.message }
      }
    },
  },
})
