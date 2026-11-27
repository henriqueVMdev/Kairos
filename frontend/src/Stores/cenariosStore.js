import { defineStore } from 'pinia'
import { analiseService } from '../services/analiseService.js'
import { clientesService } from '../services/clientesService.js'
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
    meta: null, // receita mensal desejada (opcional), em R$
    // Monte Carlo (POST /api/cenarios/monte-carlo). chave = as premissas usadas, para saber se ficou velho.
    simulacao: { estado: 'parado', resultado: null, chave: '', mensagem: '' }, // estado: parado | rodando | pronto | erro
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

    // Tudo o que muda o resultado do Monte Carlo, num texto só: se mudar, a simulação ficou velha.
    chaveSimulacao: (state) => JSON.stringify([state.premissas, state.segmento, state.meta]),
    simulacaoDesatualizada() {
      return this.simulacao.estado === 'pronto' && this.simulacao.chave !== this.chaveSimulacao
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
        const [clientes, contratos] = await Promise.all([clientesService.resumo(), clientesService.contratos()])
        this.clientes = clientes
        this.contratos = contratos
      } catch (e) {
        this.erro = e.message
      } finally {
        this.carregando = false
      }
    },

    // O Python sorteia 2.000 futuros com estas premissas (pode levar alguns segundos).
    async simularIncerteza() {
      const chave = this.chaveSimulacao
      this.simulacao = { ...this.simulacao, estado: 'rodando', mensagem: '' }
      try {
        const premissas = Object.fromEntries(Object.entries(this.premissas).map(([k, pct]) => [k, pct / 100]))
        const resultado = await analiseService.monteCarlo(premissas, this.segmento, this.meta || null)
        this.simulacao = { estado: 'pronto', resultado, chave, mensagem: '' }
      } catch (e) {
        this.simulacao = { estado: 'erro', resultado: null, chave: '', mensagem: e.message }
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
