
import axios from 'axios'

export const CHAVE_SESSAO = 'kairos_sessao'

export function lerSessao() {
  try {
    return JSON.parse(localStorage.getItem(CHAVE_SESSAO))
  } catch {
    return null
  }
}

// Mensagem para quando o servidor não responde. Em desenvolvimento acrescenta a causa mais comum.
const SEM_RESPOSTA =
  'O Kairós não respondeu. Verifique sua conexão e tente de novo em alguns instantes.' +
  (import.meta.env?.DEV ? ' (Desenvolvimento: o backend está rodando em localhost:8080?)' : '')

const ROTA_DE_LOGIN = '/auth/login'

export const http = axios.create({
  baseURL: import.meta.env?.VITE_API_URL ?? '/api',
  timeout: 190_000,
})


http.interceptors.request.use((config) => {
  const token = config.url === ROTA_DE_LOGIN ? null : lerSessao()?.token
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})


http.interceptors.response.use(
  (resposta) => resposta.data,
  (erro) => {
    const resposta = erro.response
    if (!resposta) throw new Error(SEM_RESPOSTA) 
       
    if (resposta.status === 401 && erro.config?.url !== ROTA_DE_LOGIN) {
      localStorage.removeItem(CHAVE_SESSAO)
      window.location.assign('/login?expirou=1')
      throw new Error('Sua sessão expirou. Entre de novo.')
    }

    const mensagem = resposta.data?.mensagem ?? resposta.data?.message
    // 5xx sem mensagem = servidor fora do ar (o proxy do Vite responde 500 se o backend estiver desligado).
    if (!mensagem && resposta.status >= 500) throw new Error(SEM_RESPOSTA)
    const padrao = resposta.status === 403
      ? 'Seu perfil só pode consultar os dados. Peça a um consultor para fazer esta alteração.'
      : `O servidor respondeu com erro ${resposta.status}.`
    const falha = new Error(mensagem || padrao)
    falha.status = resposta.status // a tela usa para distinguir 404 (não encontrado) de 409 (conflito)
    falha.campos = resposta.data?.campos // erros de Bean Validation, campo a campo
    throw falha
  },
)
