// Referência de necessidades por segmento e porte (base do briefing).
import { http } from './http.js'

export const necessidadesService = {
  listar: () => http.get('/necessidades'),
  criar: (dados) => http.post('/necessidades', dados),
  atualizar: (id, dados) => http.put(`/necessidades/${id}`, dados),
  excluir: (id) => http.delete(`/necessidades/${id}`),
}
