// Envio da planilha e histórico de envios.
import { http } from './http.js'

export const uploadService = {
  // { nomeArquivo, clientes: [...] } -> { criados, atualizados, descartados }
  enviarLote: (nomeArquivo, clientes) => http.post('/clientes/lote', { nomeArquivo, clientes }),
  historico: () => http.get('/telemetria'),
}
