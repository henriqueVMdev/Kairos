<!--
THESIS: O acesso ao Kairos acontece no limiar entre sinal e decisão; recusa o cartão de login genérico isolado.
OWN-WORLD: Preto profundo, branco aquecido, linhas técnicas finas, dados monocromáticos e um único sinal rosado.
STORY: A pessoa reconhece o Kairos, informa as credenciais e entra no painel.
FIRST VIEWPORT: A divisão 46/54 ocupa a tela inteira, sem moldura; campo de sinais e mensagem à esquerda, marca e formulário centrado à direita.
FORM: Split Signal, 1º de três estudos; composição A aprovada pelo usuário; staging e seed: reference-pinned.
-->
<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import KairosMark from '../Components/KairosMark.vue'
import { useAuthStore } from '../Stores/authStore.js'
import { http } from '../services/http.js'
import WebThreads from '../Components/WebThreads.vue'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const email = ref('')
const password = ref('')
const showPassword = ref(false)
const submitState = ref('idle')
// Chegou aqui porque o token venceu (api.js manda para /login?expirou=1).
const statusMessage = ref(route.query.expirou ? 'Sua sessão expirou. Entre de novo para continuar.' : '')
const reduceMotion = ref(true)
const emailInput = ref(null)
const passwordInput = ref(null)
const errors = reactive({ nome: '', email: '', password: '' })

// 'entrar' ou 'criar': o "Criar conta" abre o cadastro aberto, que cria sempre um CONSULTOR (POST /api/auth/registro).
const modo = ref('entrar')
const criando = computed(() => modo.value === 'criar')
const nome = ref('')
const nomeInput = ref(null)

let motionQuery

const submitLabel = computed(() => {
  if (submitState.value === 'submitting') return criando.value ? 'Criando conta…' : 'Validando…'
  return criando.value ? 'Criar conta' : 'Entrar'
})

function alternarModo() {
  modo.value = criando.value ? 'entrar' : 'criar'
  statusMessage.value = ''
  Object.assign(errors, { nome: '', email: '', password: '' })
  password.value = ''
  nextTick(() => (criando.value ? nomeInput : emailInput).value?.focus())
}

function validateNome() {
  errors.nome = criando.value && !nome.value.trim() ? 'Informe seu nome.' : ''
  return !errors.nome
}

function validateEmail() {
  const value = email.value.trim()
  if (!value) errors.email = 'Informe seu e-mail.'
  else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)) errors.email = 'Digite um e-mail válido.'
  else errors.email = ''
  return !errors.email
}

function validatePassword() {
  if (!password.value) errors.password = 'Informe sua senha.'
  else if (criando.value && password.value.length < 8) errors.password = 'A senha precisa ter pelo menos 8 caracteres.'
  else errors.password = ''
  return !errors.password
}

function onEmailInput() {
  if (errors.email) validateEmail()
}

function onPasswordInput() {
  if (errors.password) validatePassword()
}

async function submitLogin() {
  statusMessage.value = ''
  const isNomeValid = validateNome()
  const isEmailValid = validateEmail()
  const isPasswordValid = validatePassword()
  if (!isNomeValid || !isEmailValid || !isPasswordValid) {
    statusMessage.value = 'Revise os campos indicados para continuar.'
    nextTick(() => {
      if (!isNomeValid) nomeInput.value?.focus()
      else if (!isEmailValid) emailInput.value?.focus()
      else passwordInput.value?.focus()
    })
    return
  }

  submitState.value = 'submitting'
  // No plano gratuito do Render o servidor dorme e a primeira chamada pode levar até 1 minuto: se passar de 5 segundos,
  // explica a demora em vez de deixar a pessoa achando que travou.
  const avisoDemora = setTimeout(() => {
    statusMessage.value = 'O servidor estava dormindo e está acordando. Na primeira vez isso pode levar até 1 minuto.'
  }, 5000)
  try {
    if (criando.value) {
      // POST /api/auth/registro: cria o consultor e o acesso, e já entra logado.
      await auth.registrar(nome.value.trim(), email.value.trim(), password.value)
    } else {
      // POST /api/auth/login. Senha errada = erro com a mensagem do backend.
      await auth.login(email.value.trim(), password.value)
    }
    // Volta para a tela que a pessoa tentou abrir antes do login (router/index.js), ou o painel.
    // Só aceita caminho interno ("/..."), nunca um endereço de outro site.
    const volta = String(route.query.volta || '')
    router.push(volta.startsWith('/') && !volta.startsWith('//') ? volta : '/painel')
  } catch (erro) {
    statusMessage.value = erro.message
    password.value = ''
    nextTick(() => passwordInput.value?.focus())
  } finally {
    clearTimeout(avisoDemora)
    submitState.value = 'idle'
  }
}

function announcePendingFlow(flow) {
  statusMessage.value = `${flow} ainda não está disponível. Fale com o responsável pela sua conta.`
}

function syncMotionPreference(event) {
  reduceMotion.value = event.matches
}

onMounted(() => {
  // "Toque" no servidor: acorda o backend (e, por ele, o Python) enquanto a pessoa digita. Erro aqui não importa.
  http.get('/saude').catch(() => {})
  motionQuery = window.matchMedia('(prefers-reduced-motion: reduce)')
  reduceMotion.value = motionQuery.matches
  motionQuery.addEventListener('change', syncMotionPreference)
})

onBeforeUnmount(() => {
  motionQuery?.removeEventListener('change', syncMotionPreference)
})
</script>

<template>
  <main
    class="login-main min-h-dvh overflow-x-hidden bg-[var(--black-soft)] text-[var(--white)] [--login-signal:var(--blush)] [&_:is(a,button,input):focus-visible]:outline-[2px] [&_:is(a,button,input):focus-visible]:outline-offset-[3px] [&_:is(a,button,input):focus-visible]:outline-[var(--white)]"
  >
    <a class="fixed top-3 left-3 z-20 translate-y-[-160%] bg-[var(--white)] px-4 py-3 text-[0.75rem] text-[var(--black)] transition-transform duration-200 ease-[ease] [font-family:var(--font-mono)] focus:translate-y-0"
      href="#formulario-login">
      Pular para o formulário
    </a>

    <section
      class="login-frame grid min-h-dvh w-full grid-cols-[minmax(0,0.92fr)_minmax(0,1.08fr)] overflow-hidden bg-[var(--black-soft)] max-[42.5em]:grid-cols-1"
      aria-labelledby="login-title"
    >
      <aside
        class="login-aside relative z-0 flex min-w-0 flex-col overflow-hidden border-r border-[var(--line)] bg-kairos-black p-[clamp(1.5rem,3vw,3rem)] [isolation:isolate] after:pointer-events-none after:absolute after:inset-0 after:z-[-1] after:bg-[linear-gradient(180deg,rgba(5,5,5,0.08)_0%,rgba(5,5,5,0.12)_48%,rgba(5,5,5,0.94)_100%)] after:content-[''] max-[42.5em]:min-h-[16rem] max-[42.5em]:border-r-0 max-[42.5em]:border-b max-[42.5em]:border-b-[var(--line)] max-[35em]:min-h-[12.5rem] max-[35em]:p-[1.1rem] [@media(max-width:42.5em)_and_(max-height:40em)_and_(orientation:landscape)]:hidden"
        aria-label="Kairos — campo de sinais"
      >
        <div
          class="absolute inset-0 z-[-3] [background-image:linear-gradient(rgba(255,255,255,0.025)_0.0625em,transparent_0.0625em),linear-gradient(90deg,rgba(255,255,255,0.025)_0.0625em,transparent_0.0625em)] [background-size:4rem_4rem] [mask-image:linear-gradient(to_bottom,transparent,#000_18%,#000_82%,transparent)]"
          aria-hidden="True"
        />
        <WebThreads
          v-if="!reduceMotion"
          class="absolute! z-[-2] h-auto! w-auto! opacity-[0.9] [inset:-8%_-35%_-4%_-45%] [transform-origin:center] [transform:rotate(-7deg)_scale(1.08)] max-[42.5em]:[inset:-40%_-15%_-35%]"
          color1="#ffffff"
          color2="#f4f2ed"
          color3="#ffffff"
          :speed="0.11"
          :thread-count="7"
          :frequency="4.2"
          :spread="0.14"
          :taper="1.15"
          :position="0.53"
          fan-mode="left"
          :glow="0.015"
          :falloff="0.62"
          :thickness="1.2"
          :brightness="0.82"
          :opacity="0.9"
          :mirror="true"
          :shimmer="false"
          :grain="true"
          :grain-intensity="0.025"
          :mouse-interaction="true"
          :mouse-strength="0.12"
          aria-hidden="true"
        />
        <a
          class="group relative z-2 inline-flex min-h-11 self-start items-center gap-[0.65rem] text-[0.75rem] font-semibold text-kairos-white/68 transition-colors duration-250 ease-[ease] hover:text-[var(--white)]"
          href="/"
        >
          <span
            class="text-base [transition:transform_0.3s_var(--ease-out)] group-hover:[transform:translateX(-0.22rem)]"
            aria-hidden="true"
          >←</span>
          Voltar ao início
        </a>

        <div
          class="relative z-2 mt-6 flex justify-between text-[0.5rem] tracking-[0.08em] text-kairos-white/42 [font-family:var(--font-mono)] max-[35em]:hidden"
          aria-hidden="true"
        >
          <span>SIGNAL FIELD</span>
          <span>ACCESS / 01</span>
        </div>

        <div class="relative z-2 mt-auto max-w-[25rem]">
          <p class="m-0 text-[clamp(1.55rem,3vw,2.35rem)] leading-[1.15] font-medium tracking-[-0.035em] max-[35em]:text-[1.3rem]">
            Transformamos sinais complexos<br />em direção clara.
          </p>
          <em
            class="mt-[0.55rem] block text-[clamp(1.25rem,2.3vw,1.85rem)] font-normal text-kairos-white/62 [font-family:var(--font-display)] max-[42.5em]:text-[1.3rem] max-[35em]:mt-[0.25rem] max-[35em]:text-[1rem]"
          >
            Decisões no tempo certo.
          </em>
        </div>

        <div
          class="relative z-2 mt-12 flex justify-between border-t border-white/10 pt-4 text-[0.5rem] tracking-[0.08em] text-kairos-white/42 [font-family:var(--font-mono)] max-[42.5em]:hidden"
          aria-hidden="true"
        >
          <span>CAMPO ATIVO</span>
          <span>LAT —23.5505</span>
        </div>
      </aside>

      <section
        class="login-panel grid min-w-0 grid-rows-[auto_1fr_auto] bg-kairos-panel [padding:clamp(1.5rem,3vw,3rem)_clamp(1.5rem,5vw,5rem)_clamp(1.25rem,2vw,2rem)] max-[42.5em]:min-h-[39rem] max-[35em]:min-h-[calc(100dvh-12.5rem)] max-[35em]:[padding:1.25rem_1.125rem_max(0.875rem,env(safe-area-inset-bottom))] [@media(max-width:42.5em)_and_(max-height:40em)_and_(orientation:landscape)]:min-h-0"
      >
        <a
          class="login-brand justify-self-center text-[var(--white)] max-[35em]:justify-self-start"
          href="/"
          aria-label="Kairos — página inicial"
        >
          <KairosMark />
        </a>

        <div
          class="login-content mx-auto grid w-full min-w-0 max-w-[27rem] content-center py-[clamp(3rem,7vh,6rem)] max-[42.5em]:py-14 max-[35em]:py-6 [@media(max-height:57.5em)_and_(min-width:42.5625em)]:py-8 [@media(max-width:42.5em)_and_(max-height:40em)_and_(orientation:landscape)]:py-6"
        >
          <div class="login-intro mb-10 max-[35em]:mb-7 [@media(max-height:57.5em)_and_(min-width:42.5625em)]:mb-7">
            <span
              class="inline-flex items-center gap-[0.55rem] text-[0.56rem] tracking-[0.1em] text-[var(--muted)] [font-family:var(--font-mono)]"
            >
              <i class="size-[0.38rem] rounded-full bg-current" />
              ACESSO KAIROS
            </span>
            <h1
              id="login-title"
              class="mt-[1.15rem] mb-0 text-[clamp(2.3rem,4vw,3.6rem)] leading-none font-medium tracking-[-0.04em] max-[35em]:mt-3 max-[35em]:text-[2rem] [@media(max-height:57.5em)_and_(min-width:42.5625em)]:text-[2.3rem]"
            >
              <template v-if="!criando">Bem-vindo de <em class="font-normal text-kairos-white/72 [font-family:var(--font-display)]">volta.</em></template>
              <template v-else>Crie sua <em class="font-normal text-kairos-white/72 [font-family:var(--font-display)]">conta.</em></template>
            </h1>
            <p
              class="login-intro-copy mt-4 mb-0 max-w-[38ch] text-[0.85rem] leading-[1.65] text-kairos-muted max-[35em]:mt-3 max-[35em]:text-[0.8rem] max-[35em]:leading-[1.55] [@media(max-height:57.5em)_and_(min-width:42.5625em)]:mt-3"
            >
              <template v-if="!criando">Acesse o Kairos para continuar sua jornada entre sinais, cenários e decisões.</template>
              <template v-else>A conta é de consultor: você poderá enviar planilhas, cadastrar e editar clientes.</template>
            </p>
          </div>

          <form
            id="formulario-login"
            class="login-form grid min-w-0 gap-[1.35rem] max-[35em]:gap-4 [@media(max-height:57.5em)_and_(min-width:42.5625em)]:gap-4"
            novalidate
            @submit.prevent="submitLogin"
          >
            <div v-if="criando" class="grid min-w-0 gap-[0.55rem]">
              <label class="text-[0.75rem] font-semibold text-kairos-white/88" for="login-nome">Nome</label>
              <input
                id="login-nome"
                ref="nomeInput"
                class="h-[3.4rem] w-full rounded-sm border border-white/12 bg-white/5.5 px-4 py-0 text-[0.85rem] text-[var(--white)] outline-[0.0625em] outline-offset-2 outline-transparent transition-[border-color,background,outline-color] duration-200 ease-[ease] placeholder:text-[var(--muted)] placeholder:opacity-100 hover:border-white/24 focus:border-kairos-white/68 focus:bg-white/7.5 focus:outline-kairos-white/26 aria-[invalid=true]:border-[var(--login-signal)] aria-[invalid=true]:outline-kairos-blush/24 aria-[invalid=true]:focus:border-[var(--login-signal)] aria-[invalid=true]:focus:outline-kairos-blush/24 max-[35em]:text-base"
                v-model="nome"
                type="text"
                name="nome"
                autocomplete="name"
                placeholder="Como aparece nas planilhas"
                :aria-invalid="Boolean(errors.nome)"
                :aria-describedby="errors.nome ? 'login-nome-error' : undefined"
                @blur="validateNome"
              />
              <span v-if="errors.nome" id="login-nome-error" class="text-[0.68rem] leading-[1.4] text-[var(--login-signal)]">
                {{ errors.nome }}
              </span>
            </div>

            <div class="grid min-w-0 gap-[0.55rem]">
              <label class="text-[0.75rem] font-semibold text-kairos-white/88" for="login-email">E-mail</label>
              <input
                id="login-email"
                ref="emailInput"
                class="h-[3.4rem] w-full rounded-sm border border-white/12 bg-white/5.5 px-4 py-0 text-[0.85rem] text-[var(--white)] outline-[0.0625em] outline-offset-2 outline-transparent transition-[border-color,background,outline-color] duration-200 ease-[ease] placeholder:text-[var(--muted)] placeholder:opacity-100 hover:border-white/24 focus:border-kairos-white/68 focus:bg-white/7.5 focus:outline-kairos-white/26 aria-[invalid=true]:border-[var(--login-signal)] aria-[invalid=true]:outline-kairos-blush/24 aria-[invalid=true]:focus:border-[var(--login-signal)] aria-[invalid=true]:focus:outline-kairos-blush/24 max-[35em]:text-base"
                v-model="email"
                type="email"
                name="email"
                autocomplete="email"
                inputmode="email"
                placeholder="voce@empresa.com"
                :aria-invalid="Boolean(errors.email)"
                :aria-describedby="errors.email ? 'login-email-error' : undefined"
                @blur="validateEmail"
                @input="onEmailInput"
              />
              <span
                v-if="errors.email"
                id="login-email-error"
                class="text-[0.68rem] leading-[1.4] text-[var(--login-signal)]"
              >
                {{ errors.email }}
              </span>
            </div>

            <div class="grid min-w-0 gap-[0.55rem]">
              <div class="flex items-center justify-between gap-4 max-[35em]:flex-wrap max-[35em]:items-start">
                <label class="text-[0.75rem] font-semibold text-kairos-white/88" for="login-password">Senha</label>
                <button
                  v-if="!criando"
                  class="inline-flex min-h-11 cursor-pointer items-center border-0 bg-transparent p-0 text-[0.68rem] text-[var(--muted)] underline decoration-transparent underline-offset-[0.25rem] transition-[color,text-decoration-color] duration-200 ease-[ease] hover:text-[var(--white)] hover:decoration-current"
                  type="button"
                  @click="announcePendingFlow('A recuperação de senha')"
                >
                  Esqueci minha senha
                </button>
              </div>
              <div class="relative">
                <input
                  id="login-password"
                  ref="passwordInput"
                  class="h-[3.4rem] w-full rounded-sm border border-white/12 bg-white/5.5 py-0 pr-[3.4rem] pl-4 text-[0.85rem] text-[var(--white)] outline-[1px] outline-offset-2 outline-transparent transition-[border-color,background,outline-color] duration-200 ease-[ease] placeholder:text-[var(--muted)] placeholder:opacity-100 hover:border-white/24 focus:border-kairos-white/68 focus:bg-white/7.5 focus:outline-kairos-white/26 aria-[invalid=true]:border-[var(--login-signal)] aria-[invalid=true]:outline-kairos-blush/24 aria-[invalid=true]:focus:border-[var(--login-signal)] aria-[invalid=true]:focus:outline-kairos-blush/24 max-[35em]:text-base"
                  v-model="password"
                  :type="showPassword ? 'text' : 'password'"
                  name="password"
                  :autocomplete="criando ? 'new-password' : 'current-password'"
                  :placeholder="criando ? 'Mínimo de 8 caracteres' : 'Digite sua senha'"
                  :aria-invalid="Boolean(errors.password)"
                  :aria-describedby="errors.password ? 'login-password-error' : undefined"
                  @blur="validatePassword"
                  @input="onPasswordInput"
                />
                <button
                  class="absolute top-1/2 right-[0.55rem] grid size-11 -translate-y-1/2 cursor-pointer place-items-center rounded-full border-0 bg-transparent p-0 text-[var(--muted)] transition-[color,background] duration-200 ease-[ease] hover:bg-white/6 hover:text-[var(--white)]"
                  type="button"
                  :aria-label="showPassword ? 'Ocultar senha' : 'Mostrar senha'"
                  :aria-pressed="showPassword"
                  @click="showPassword = !showPassword"
                >
                  <svg
                    v-if="!showPassword"
                    class="w-[1.1rem] fill-none stroke-current [stroke-linecap:round] [stroke-linejoin:round] [stroke-width:1.5]"
                    viewBox="0 0 24 24"
                    aria-hidden="true"
                  >
                    <path d="M2.8 12s3.4-5 9.2-5 9.2 5 9.2 5-3.4 5-9.2 5-9.2-5-9.2-5Z" />
                    <circle cx="12" cy="12" r="2.4" />
                  </svg>
                  <svg
                    v-else
                    class="w-[1.1rem] fill-none stroke-current [stroke-linecap:round] [stroke-linejoin:round] [stroke-width:1.5]"
                    viewBox="0 0 24 24"
                    aria-hidden="true"
                  >
                    <path d="m4 4 16 16M9.8 7.3A9.8 9.8 0 0 1 12 7c5.8 0 9.2 5 9.2 5a14 14 0 0 1-2.3 2.7M14.3 16.7A9 9 0 0 1 12 17c-5.8 0-9.2-5-9.2-5a14 14 0 0 1 2.4-2.8" />
                  </svg>
                </button>
              </div>
              <span
                v-if="errors.password"
                id="login-password-error"
                class="text-[0.68rem] leading-[1.4] text-[var(--login-signal)]"
              >
                {{ errors.password }}
              </span>
            </div>

            <button
              class="login-submit mt-[0.35rem] inline-flex min-h-[3.55rem] w-full cursor-pointer items-center justify-between rounded-sm border border-[var(--white)] bg-[var(--white)] px-[1.15rem] py-0 text-[0.75rem] font-bold text-[var(--black)] transition-[background,color,border-color] duration-250 ease-[ease] enabled:hover:bg-[var(--black)] enabled:hover:text-[var(--white)] disabled:cursor-wait disabled:border-kairos-muted disabled:bg-kairos-muted disabled:text-kairos-black-soft"
              type="submit"
              :disabled="submitState === 'submitting'"
            >
              <span>{{ submitLabel }}</span>
              <span
                v-if="submitState === 'submitting'"
                class="login-spinner size-[0.95rem] rounded-full border border-current border-r-transparent"
                aria-hidden="true"
              />
              <span v-else aria-hidden="true">↗</span>
            </button>

            <p
              class="login-signup mt-[0.15rem] mb-0 flex flex-wrap items-center justify-center gap-1 text-center text-[0.68rem] text-kairos-muted"
            >
              {{ criando ? 'Já tem acesso?' : 'Ainda não tem acesso?' }}
              <button
                class="inline-flex min-h-11 cursor-pointer items-center border-0 bg-transparent p-0 text-[0.68rem] text-[var(--white)] underline decoration-transparent underline-offset-[0.25rem] transition-[color,text-decoration-color] duration-200 ease-[ease] hover:text-[var(--white)] hover:decoration-current"
                type="button"
                @click="alternarModo"
              >
                {{ criando ? 'Entrar' : 'Criar conta' }}
              </button>
            </p>

            <p
              class="login-status m-0 items-start gap-[0.6rem] border-t border-[var(--line)] pt-[0.8rem] text-[0.68rem] leading-normal text-[var(--muted)]"
              :class="statusMessage ? 'flex' : 'hidden'"
              role="status"
              aria-live="polite"
              aria-atomic="true"
            >
              <i
                v-if="statusMessage"
                class="mt-[0.33rem] size-[0.38rem] flex-none rounded-full bg-current text-[var(--login-signal)]"
                aria-hidden="true"
              />
              {{ statusMessage }}
            </p>
          </form>
        </div>

        <footer
          class="flex items-center justify-between gap-4 border-t border-white/8 pt-4 text-[0.5rem] tracking-[0.08em] text-kairos-muted [font-family:var(--font-mono)] max-[35em]:justify-start max-[35em]:leading-normal"
        >
          <span>ACESSO PROTEGIDO — SESSÃO DE 8 HORAS</span>
          <span class="flex items-center gap-[0.45rem] max-[35em]:hidden">
            <i class="size-[0.38rem] rounded-full bg-current text-[var(--white)]" aria-hidden="true" />
            INTERFACE PRONTA
          </span>
        </footer>
      </section>
    </section>
  </main>
</template>

<style scoped>
.login-spinner {
  animation: login-spin 0.7s linear infinite;
}

@keyframes login-spin { to { transform: rotate(360deg); } }

@media (min-width: 42.5625em) and (max-width: 60em) and (max-height: 37.5em) and (orientation: landscape) {
  .login-frame {
    grid-template-columns: minmax(0, 1fr);
  }

  .login-aside {
    display: none;
  }

  .login-panel {
    min-height: 0;
    padding: 0.75rem 1.5rem 0.25rem;
  }

  .login-brand {
    justify-self: start;
  }

  .login-content {
    max-width: 48rem;
    padding-block: 0.25rem;
  }

  .login-intro {
    margin-bottom: 1rem;
  }

  .login-intro h1 {
    margin-top: 0.75rem;
    font-size: 2rem;
  }

  .login-intro-copy {
    display: none;
  }

  .login-form {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 1rem;
  }

  .login-submit,
  .login-signup {
    align-self: center;
  }

  .login-status {
    grid-column: 1 / -1;
  }
}

@media (prefers-reduced-motion: reduce) {
  .login-spinner {
    animation: none;
  }
}
</style>
