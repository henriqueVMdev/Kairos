// Tabela de preços dos serviços (base da receita estimada).
import { http } from './http.js'

export const precosService = {
  listar: () => http.get('/precos'),
  salvar: (precos) => http.put('/precos', precos),
}
