// Chamadas à API do backend. Em desenvolvimento, o Vite repassa /api para http://localhost:8080
// (ver vite.config.js). Em produção, defina VITE_API_URL com o endereço publicado.
const BASE = import.meta.env?.VITE_API_URL ?? '/api'

// Onde a sessão (token + usuário) fica guardada no navegador. O authStore escreve, o api.js lê.
export const CHAVE_SESSAO = 'kairos_sessao'

export function lerSessao() {
  try {
    return JSON.parse(localStorage.getItem(CHAVE_SESSAO))
  } catch {
    return null
  }
}

// Mensagem para quando o servidor não responde. Em desenvolvimento (npm run dev) acrescenta a causa
// mais comum, para quem está programando; no build de produção o consultor vê só a primeira frase.
const SEM_RESPOSTA =
  'O Kairos não respondeu. Verifique sua conexão e tente de novo em alguns instantes.' +
  (import.meta.env?.DEV ? ' (Desenvolvimento: o backend está rodando em localhost:8080? cd backend && ./mvnw spring-boot:run)' : '')

export async function api(caminho, { method = 'GET', body } = {}) {
  // O login não leva token: quem chama ainda não tem um. E um token velho (vencido) no login
  // faria o backend recusar a requisição antes mesmo de conferir a senha.
  const rotaDeLogin = caminho === '/auth/login'
  const token = rotaDeLogin ? null : lerSessao()?.token

  const headers = {}
  if (body) headers['Content-Type'] = 'application/json'
  if (token) headers.Authorization = `Bearer ${token}`

  let resposta
  try {
    resposta = await fetch(BASE + caminho, {
      method,
      headers,
      body: body ? JSON.stringify(body) : undefined,
    })
  } catch {
    throw new Error(SEM_RESPOSTA)
  }

  // 401 fora do login = sem token, token vencido (8 h) ou inválido. Limpa a sessão e volta para o login.
  // window.location (e não o router) recarrega a página: o estado das stores começa limpo.
  if (resposta.status === 401 && !rotaDeLogin) {
    localStorage.removeItem(CHAVE_SESSAO)
    window.location.assign('/login?expirou=1')
    throw new Error('Sua sessão expirou. Entre de novo.')
  }

  if (!resposta.ok) {
    // O backend manda { message: "..." } nos erros 400/404 (server.error.include-message).
    const erro = await resposta.json().catch(() => ({}))
    // 5xx sem mensagem = servidor fora do ar ou com falha (o proxy do Vite responde 500 se o backend estiver desligado).
    if (!erro.message && resposta.status >= 500) {
      throw new Error(SEM_RESPOSTA)
    }
    // 403 = logado, mas o perfil não pode fazer isso (CLIENTE tentando editar). O Spring Security não manda mensagem.
    const padrao = resposta.status === 403
      ? 'Seu perfil só pode consultar os dados. Peça a um consultor para fazer esta alteração.'
      : `O servidor respondeu com erro ${resposta.status}.`
    const falha = new Error(erro.message || padrao)
    falha.status = resposta.status // a tela usa para distinguir 404 (não encontrado) de 409 (conflito)
    throw falha
  }
  // 204 No Content e 201 sem corpo: não há JSON para ler.
  const texto = await resposta.text()
  return texto ? JSON.parse(texto) : null
}
