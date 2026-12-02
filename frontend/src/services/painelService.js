// Painel: o resumo da carteira e os retornos combinados com os clientes.
import { http } from './http.js'

export const painelService = {
  // Sem envioId: a carteira inteira. Com envioId: só os clientes que vieram naquela planilha.
  painel: (envioId) => http.get(envioId ? `/painel/envio/${envioId}` : '/painel'),
  // Todos os envios de planilha, do mais recente para o mais antigo (o seletor do painel).
  envios: () => http.get('/telemetria'),
  retornos: () => http.get('/atendimentos/retornos'),
  marcarRetorno: (atendimentoId) => http.patch(`/atendimentos/${atendimentoId}/retorno`, { feito: true }),
}
