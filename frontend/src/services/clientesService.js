// Clientes e tudo o que pende deles na ficha: contratos, serviços, briefing e atendimentos.
import { http } from './http.js'

export const clientesService = {
  resumo: () => http.get('/clientes/resumo'),
  detalhe: (id) => http.get(`/clientes/${id}/detalhe`),
  analise: (id) => http.get(`/clientes/${id}/analise`),
  criar: (dados) => http.post('/clientes', dados), // -> { id }
  editar: (id, dados) => http.put(`/clientes/${id}`, dados),
  excluir: (id) => http.delete(`/clientes/${id}`),

  contratos: () => http.get('/contratos'),
  criarContrato: (clienteId, dados) => http.post(`/clientes/${clienteId}/contratos`, dados),
  mudarStatusContrato: (contratoId, status) => http.patch(`/contratos/${contratoId}/status`, { status }),
  excluirContrato: (contratoId) => http.delete(`/contratos/${contratoId}`),
  adicionarServico: (contratoId, dados) => http.post(`/contratos/${contratoId}/servicos`, dados),
  excluirServico: (servicoId) => http.delete(`/servicos/${servicoId}`),

  briefing: (id) => http.get(`/clientes/${id}/briefing`),
  atendimentos: (id) => http.get(`/clientes/${id}/atendimentos`),
  registrarAtendimento: (id, dados) => http.post(`/clientes/${id}/atendimentos`, dados),
  marcarRetorno: (atendimentoId, feito) => http.patch(`/atendimentos/${atendimentoId}/retorno`, { feito }),
  excluirAtendimento: (atendimentoId) => http.delete(`/atendimentos/${atendimentoId}`),
}
