// Login e criação de acessos (POST /api/auth/...).
import { http } from './http.js'

export const authService = {
  // { token, email, role, consultor }
  login: (email, senha) => http.post('/auth/login', { email, senha }),
  // Só um CONSULTOR logado consegue (o backend responde 403 para os outros).
  cadastrar: (dados) => http.post('/auth/cadastro', dados),
}
