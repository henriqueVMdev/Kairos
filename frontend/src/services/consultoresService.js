// Gestão de consultores e dos acessos deles.
import { http } from './http.js'

export const consultoresService = {
  resumo: () => http.get('/consultores/resumo'),
  criar: (nome) => http.post('/consultores', { nome }),
}
