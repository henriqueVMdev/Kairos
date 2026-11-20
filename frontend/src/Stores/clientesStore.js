import { defineStore } from 'pinia'
import { api } from '../lib/api.js'

// STATE: a lista de clientes (/clientes), os filtros dela e o cliente aberto (/clientes/:id).
// Os filtros ficam na store para continuarem iguais quando o consultor volta do detalhe para a lista.
export const useClientesStore = defineStore('clientes', {
  state: () => ({
    lista: null,
    carregandoLista: false,
    erroLista: '',
    filtros: { busca: '', nivel: '', segmento: '', ordem: 'faturamento' },
    pagina: 0,

    detalhe: null,
    // Análise do negócio do cliente aberto (GET /api/clientes/{id}/analise): resumo, pares, serviços, evolução.
    analise: null,
    carregandoDetalhe: false,
    erroDetalhe: '',
    naoEncontrado: false,
  }),

  getters: {
    segmentos: (state) => [...new Set((state.lista ?? []).map((c) => c.segmento))].sort((a, b) => a.localeCompare(b, 'pt-BR')),

    filtrados(state) {
      const busca = normalizar(state.filtros.busca)
      const { nivel, segmento, ordem } = state.filtros
      const lista = (state.lista ?? []).filter(
        (c) =>
          (!busca || normalizar(c.nome).includes(busca) || normalizar(c.codigo).includes(busca) ||
            normalizar(c.consultor).includes(busca)) &&
          (!nivel || c.nivel === nivel) &&
          (!segmento || c.segmento === segmento)
      )
      const ordenar = {
        // A API já devolve do maior para o menor (pelo valor exato ou pela faixa); null = mantém essa ordem.
        faturamento: null,
        nome: (a, b) => a.nome.localeCompare(b.nome, 'pt-BR'),
        sinais: (a, b) => b.sinaisCriticos - a.sinaisCriticos || b.insights - a.insights,
      }
      const comparar = ordenar[ordem]
      return comparar ? [...lista].sort(comparar) : lista
    },
  },

  actions: {
    async carregarLista() {
      this.carregandoLista = true
      this.erroLista = ''
      try {
        this.lista = await api('/clientes/resumo')
      } catch (e) {
        this.erroLista = e.message
      } finally {
        this.carregandoLista = false
      }
    },

    async carregarDetalhe(id, { silencioso = false } = {}) {
      if (!silencioso) {
        this.carregandoDetalhe = true
        this.detalhe = null
        this.analise = null
      }
      this.erroDetalhe = ''
      this.naoEncontrado = false
      try {
        // As duas ao mesmo tempo. A análise falhar não pode esconder a ficha: catch próprio, vira null.
        const [detalhe, analise] = await Promise.all([
          api(`/clientes/${id}/detalhe`),
          api(`/clientes/${id}/analise`).catch(() => null),
        ])
        this.detalhe = detalhe
        this.analise = analise
      } catch (e) {
        if (e.status === 404) this.naoEncontrado = true
        else this.erroDetalhe = e.message
      } finally {
        this.carregandoDetalhe = false
      }
    },

    // As ações abaixo gravam e recarregam o detalhe em silêncio (sem esqueleto), para a tela não piscar.
    // Em caso de erro, a exceção sobe para a tela mostrar a mensagem perto do formulário.
    async editarCliente(id, dados) {
      await api(`/clientes/${id}`, { method: 'PUT', body: dados })
      await this.carregarDetalhe(id, { silencioso: true })
    },

    async mudarStatus(clienteId, contratoId, status) {
      await api(`/contratos/${contratoId}/status`, { method: 'PATCH', body: { status } })
      await this.carregarDetalhe(clienteId, { silencioso: true })
    },

    async novoContrato(clienteId, dados) {
      await api(`/clientes/${clienteId}/contratos`, { method: 'POST', body: dados })
      await this.carregarDetalhe(clienteId, { silencioso: true })
    },

    async novoServico(clienteId, contratoId, dados) {
      await api(`/contratos/${contratoId}/servicos`, { method: 'POST', body: dados })
      await this.carregarDetalhe(clienteId, { silencioso: true })
    },

    // Exclusões. O backend apaga junto o que depende do item (ver ClienteService.excluir).
    async excluirCliente(id) {
      await api(`/clientes/${id}`, { method: 'DELETE' })
      this.detalhe = null
      this.lista = null // a lista mudou; recarrega ao voltar para /clientes
    },

    async excluirContrato(clienteId, contratoId) {
      await api(`/contratos/${contratoId}`, { method: 'DELETE' })
      await this.carregarDetalhe(clienteId, { silencioso: true })
      this.lista = null // contratos ativos da lista podem ter mudado
    },

    async excluirServico(clienteId, servicoId) {
      await api(`/servicos/${servicoId}`, { method: 'DELETE' })
      await this.carregarDetalhe(clienteId, { silencioso: true })
    },

    async recalcularSinais(clienteId) {
      await api('/insights/recalcular', { method: 'POST' })
      await this.carregarDetalhe(clienteId, { silencioso: true })
      this.lista = null // a lista também mudou; recarrega da próxima vez
    },
  },
})

// "Clínica  Vida" -> "clinica vida": busca sem diferenciar acento, maiúscula ou espaço duplo.
function normalizar(texto) {
  return String(texto ?? '')
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase()
    .replace(/\s+/g, ' ')
    .trim()
}
