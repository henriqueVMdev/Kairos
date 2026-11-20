import { defineStore } from 'pinia'
import { api } from '../lib/api.js'
import { montarBase, simular } from '../lib/cenarios.js'

// Premissas de partida (em %): um cenário moderado, para a tela já abrir mostrando algum efeito.
export const PREMISSAS_PADRAO = { cParaB: 10, bParaA: 5, pendentes: 50, ativar: 10, perda: 5 }

// STATE: os dados de hoje (clientes e contratos) e as premissas que o consultor mexe.
// Nada aqui é enviado ao backend: a simulação é só no navegador.
export const useCenariosStore = defineStore('cenarios', {
  state: () => ({
    clientes: null,
    contratos: null,
    carregando: false,
    erro: '',
    segmento: '', // '' = carteira toda
    premissas: { ...PREMISSAS_PADRAO },
  }),

  getters: {
    carregado: (state) => Boolean(state.clientes && state.contratos),
    segmentos: (state) => [...new Set((state.clientes ?? []).map((c) => c.segmento))].sort((a, b) => a.localeCompare(b, 'pt-BR')),

    // A carteira de hoje (do segmento escolhido). Recalcula sozinho quando o segmento muda.
    base(state) {
      if (!this.carregado) return null
      const clientes = state.segmento ? state.clientes.filter((c) => c.segmento === state.segmento) : state.clientes
      return montarBase(clientes, state.contratos)
    },

    // O "depois". Os controles trabalham em % (0 a 100); a conta, em fração (0 a 1).
    resultado(state) {
      if (!this.base) return null
      const fracoes = Object.fromEntries(Object.entries(state.premissas).map(([chave, pct]) => [chave, pct / 100]))
      return simular(this.base, fracoes)
    },
  },

  actions: {
    async carregar() {
      this.carregando = true
      this.erro = ''
      try {
        // As duas chamadas ao mesmo tempo: Promise.all espera as duas terminarem.
        const [clientes, contratos] = await Promise.all([api('/clientes/resumo'), api('/contratos')])
        this.clientes = clientes
        this.contratos = contratos
      } catch (e) {
        this.erro = e.message
      } finally {
        this.carregando = false
      }
    },

    zerar() {
      for (const chave in this.premissas) this.premissas[chave] = 0
    },

    restaurar() {
      this.premissas = { ...PREMISSAS_PADRAO }
    },
  },
})
