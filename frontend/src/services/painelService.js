// Painel: o resumo da carteira e os retornos combinados com os clientes.
import { http } from './http.js'

export const painelService = {
  painel: () => http.get('/painel'),
  retornos: () => http.get('/atendimentos/retornos'),
  marcarRetorno: (atendimentoId) => http.patch(`/atendimentos/${atendimentoId}/retorno`, { feito: true }),
}
