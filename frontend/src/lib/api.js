// Chamadas à API do backend. Em desenvolvimento, o Vite repassa /api para http://localhost:8080
// (ver vite.config.js). Em produção, defina VITE_API_URL com o endereço publicado.
const BASE = import.meta.env?.VITE_API_URL ?? '/api'

// Mensagem para quando o servidor não responde. Em desenvolvimento (npm run dev) acrescenta a causa
// mais comum, para quem está programando; no build de produção o consultor vê só a primeira frase.
const SEM_RESPOSTA =
  'O Kairos não respondeu. Verifique sua conexão e tente de novo em alguns instantes.' +
  (import.meta.env?.DEV ? ' (Desenvolvimento: o backend está rodando em localhost:8080? cd backend && ./mvnw spring-boot:run)' : '')

export async function api(caminho, { method = 'GET', body } = {}) {
  let resposta
  try {
    resposta = await fetch(BASE + caminho, {
      method,
      headers: body ? { 'Content-Type': 'application/json' } : undefined,
      body: body ? JSON.stringify(body) : undefined,
    })
  } catch {
    throw new Error(SEM_RESPOSTA)
  }

  if (!resposta.ok) {
    // O backend manda { message: "..." } nos erros 400/404 (server.error.include-message).
    const erro = await resposta.json().catch(() => ({}))
    // 5xx sem mensagem = servidor fora do ar ou com falha (o proxy do Vite responde 500 se o backend estiver desligado).
    if (!erro.message && resposta.status >= 500) {
      throw new Error(SEM_RESPOSTA)
    }
    const falha = new Error(erro.message || `O servidor respondeu com erro ${resposta.status}.`)
    falha.status = resposta.status // a tela usa para distinguir 404 (não encontrado) de 409 (conflito)
    throw falha
  }
  // 204 No Content e 201 sem corpo: não há JSON para ler.
  const texto = await resposta.text()
  return texto ? JSON.parse(texto) : null
}
