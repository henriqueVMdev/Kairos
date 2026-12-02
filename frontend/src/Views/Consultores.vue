<script setup>
import { nextTick, onMounted, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { Plus, RotateCw, KeyRound, LoaderCircle } from 'lucide-vue-next'
import AppHeader from '../Components/AppHeader.vue'
import { useConsultoresStore } from '../Stores/consultoresStore.js'
import { useClientesStore } from '../Stores/clientesStore.js'
import { useAuthStore } from '../Stores/authStore.js'

const store = useConsultoresStore()
const clientes = useClientesStore()
const auth = useAuthStore()
onMounted(() => store.carregar())

const dataCurta = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric' })
const formatarData = (iso) => (iso ? dataCurta.format(new Date(iso)) : 'nunca')

// Aviso depois de criar consultor ou acesso.
const aviso = ref('')

// Abre a lista de clientes já filtrada por este consultor (o filtro fica no clientesStore).
function verClientes(nome) {
  clientes.filtros.busca = nome
}

// ---------- novo consultor ----------
// formulario: null (fechado) | 'novo' | { consultor } (criar acesso)
const formulario = ref(null)
const campoInicial = ref(null)
const form = reactive({ nome: '', email: '', senha: '' })
const erros = reactive({ nome: '', email: '', senha: '', geral: '' })
const salvando = ref(false)

function abrir(qual) {
  formulario.value = qual
  aviso.value = ''
  Object.assign(form, { nome: '', email: '', senha: '' })
  Object.assign(erros, { nome: '', email: '', senha: '', geral: '' })
  nextTick(() => campoInicial.value?.focus())
}

async function salvar() {
  Object.assign(erros, { nome: '', email: '', senha: '', geral: '' })
  const novo = formulario.value === 'novo'
  if (novo && !form.nome.trim()) erros.nome = 'Informe o nome do consultor.'
  if (!novo && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) erros.email = 'Digite um e-mail válido.'
  if (!novo && form.senha.length < 8) erros.senha = 'A senha precisa ter pelo menos 8 caracteres.'
  if (erros.nome || erros.email || erros.senha) return

  salvando.value = true
  try {
    if (novo) {
      await store.criarConsultor(form.nome.trim())
      aviso.value = `${form.nome.trim()} foi adicionado. Os clientes dele aparecem aqui quando a planilha trouxer esse nome na coluna de consultor.`
    } else {
      const { consultor } = formulario.value
      await store.criarAcesso(consultor.id, form.email.trim(), form.senha)
      aviso.value = `Acesso criado: ${consultor.nome} já pode entrar com ${form.email.trim().toLowerCase()}.`
    }
    formulario.value = null
  } catch (e) {
    erros.geral = e.message
  } finally {
    salvando.value = false
  }
}
</script>

<template>
  <div class="min-h-dvh bg-[var(--black)] text-kairos-white [font-variant-numeric:tabular-nums]">
    <AppHeader />

    <main class="kairos-container pt-8 pb-16 sm:pt-10">
      <div class="flex flex-wrap items-end justify-between gap-4">
        <h1 class="text-[clamp(1.75rem,3.2vw,2.5rem)] leading-[1.1] font-medium tracking-[-0.035em]">
          Consultores
          <span v-if="store.lista" class="ml-2 font-mono text-[1.3rem] font-normal text-kairos-muted">{{ store.lista.length }}</span>
        </h1>
        <button v-if="auth.podeEditar && formulario !== 'novo'" type="button" class="botao-secundario" @click="abrir('novo')">
          <Plus class="size-4" aria-hidden="true" /> Novo consultor
        </button>
      </div>

      <p v-if="aviso" role="status" class="mt-4 text-sm text-kairos-muted">{{ aviso }}</p>

      <!-- Formulário: novo consultor ou criar acesso -->
      <form
        v-if="formulario"
        class="formulario mt-6"
        novalidate
        :aria-labelledby="'t-form'"
        @submit.prevent="salvar"
        @keydown.esc="formulario = null"
      >
        <h2 id="t-form" class="font-medium">
          <template v-if="formulario === 'novo'">Novo consultor</template>
          <template v-else>Criar acesso para {{ formulario.consultor.nome }}</template>
        </h2>
        <p v-if="formulario !== 'novo'" class="mt-1 text-sm text-kairos-muted">
          O consultor entra com este e-mail e senha e pode enviar planilhas, editar clientes e criar acessos.
        </p>

        <div class="campos mt-4">
          <div v-if="formulario === 'novo'">
            <label class="rotulo" for="f-nome">Nome, como aparece na planilha</label>
            <input id="f-nome" ref="campoInicial" v-model="form.nome" class="campo" autocomplete="off" :aria-invalid="!!erros.nome" aria-describedby="e-nome" />
            <p v-if="erros.nome" id="e-nome" class="erro-campo">{{ erros.nome }}</p>
          </div>
          <template v-else>
            <div>
              <label class="rotulo" for="f-email">E-mail</label>
              <input id="f-email" ref="campoInicial" v-model="form.email" type="email" class="campo" autocomplete="off" :aria-invalid="!!erros.email" aria-describedby="e-email" />
              <p v-if="erros.email" id="e-email" class="erro-campo">{{ erros.email }}</p>
            </div>
            <div>
              <label class="rotulo" for="f-senha">Senha inicial</label>
              <input id="f-senha" v-model="form.senha" type="password" class="campo" autocomplete="new-password" :aria-invalid="!!erros.senha" aria-describedby="e-senha" />
              <p v-if="erros.senha" id="e-senha" class="erro-campo">{{ erros.senha }}</p>
            </div>
          </template>
        </div>

        <p v-if="erros.geral" role="alert" class="mt-4 text-sm text-kairos-blush">{{ erros.geral }}</p>

        <div class="mt-5 flex flex-wrap gap-3">
          <button type="submit" class="botao-primario" :disabled="salvando">
            <LoaderCircle v-if="salvando" class="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
            {{ formulario === 'novo' ? 'Adicionar consultor' : 'Criar acesso' }}
          </button>
          <button type="button" class="botao-secundario" @click="formulario = null">Cancelar</button>
        </div>
      </form>

      <div
        v-if="store.erro"
        role="alert"
        class="mt-6 flex flex-wrap items-center justify-between gap-4 rounded-[0.7rem] border border-kairos-blush/40 bg-kairos-blush/[0.06] px-5 py-4"
      >
        <p class="text-sm text-kairos-blush">{{ store.erro }}</p>
        <button type="button" class="botao-secundario" :disabled="store.carregando" @click="store.carregar()">
          <RotateCw class="size-4" aria-hidden="true" /> Tentar de novo
        </button>
      </div>

      <section
        v-else-if="store.lista && !store.lista.length"
        class="mt-8 rounded-[0.7rem] border border-[var(--line)] bg-[var(--black-soft)] p-[clamp(2rem,6vw,4rem)]"
      >
        <h2 class="text-xl font-medium">Nenhum consultor ainda</h2>
        <p class="mt-2 max-w-[56ch] text-kairos-muted">
          Os consultores entram sozinhos pela coluna "consultor" da planilha, ou podem ser adicionados aqui.
        </p>
      </section>

      <div v-else class="placa mt-6" :aria-busy="store.carregando && !store.lista">
        <table class="tabela">
          <thead>
            <tr>
              <th scope="col">Consultor</th>
              <th scope="col" class="direita">Clientes</th>
              <th scope="col" class="col-larga">Nível A · B · C</th>
              <th scope="col" class="direita col-larga">Contratos ativos</th>
              <th scope="col" class="direita col-larga">Sinais críticos</th>
              <th scope="col" class="col-larga">Último envio</th>
              <th scope="col" class="col-acesso">Acesso</th>
            </tr>
          </thead>
          <tbody v-if="store.lista">
            <tr v-for="c in store.lista" :key="c.id">
              <th scope="row" class="consultor">
                <RouterLink to="/clientes" class="nome" @click="verClientes(c.nome)">{{ c.nome }}</RouterLink>
                <span class="sub">
                  {{ c.contratosAtivos }} {{ c.contratosAtivos === 1 ? 'contrato ativo' : 'contratos ativos' }}
                  <span v-if="c.sinaisCriticos" class="text-kairos-blush">· {{ c.sinaisCriticos }} {{ c.sinaisCriticos === 1 ? 'sinal crítico' : 'sinais críticos' }}</span>
                </span>
                <!-- no celular a coluna Acesso some e o acesso vem aqui, com o e-mail inteiro -->
                <span class="acesso-celular">
                  <span v-if="c.login" class="mono break-all text-kairos-muted">{{ c.login }}</span>
                  <button v-else-if="auth.podeEditar" type="button" class="link-acao" @click="abrir({ consultor: c })">
                    <KeyRound class="size-4" aria-hidden="true" /> Criar acesso
                  </button>
                  <span v-else class="text-kairos-muted">sem acesso</span>
                </span>
              </th>
              <td class="mono direita">{{ c.clientes }}</td>
              <td class="mono col-larga text-kairos-muted">{{ c.porNivel.A }} · {{ c.porNivel.B }} · {{ c.porNivel.C }}</td>
              <td class="mono direita col-larga">{{ c.contratosAtivos }}</td>
              <td class="mono direita col-larga" :class="c.sinaisCriticos ? 'text-kairos-blush' : 'text-kairos-muted'">{{ c.sinaisCriticos }}</td>
              <td class="col-larga text-kairos-muted">
                <span class="mono">{{ formatarData(c.ultimoEnvio) }}</span>
                <span v-if="c.envios > 1"> · {{ c.envios }} envios</span>
              </td>
              <td class="acesso col-acesso">
                <span v-if="c.login" class="mono block max-w-[22ch] truncate text-kairos-muted" :title="c.login">{{ c.login }}</span>
                <button v-else-if="auth.podeEditar" type="button" class="link-acao" @click="abrir({ consultor: c })">
                  <KeyRound class="size-4" aria-hidden="true" /> Criar acesso
                </button>
                <span v-else class="text-kairos-muted">sem acesso</span>
              </td>
            </tr>
          </tbody>
          <tbody v-else aria-hidden="true">
            <tr v-for="n in 4" :key="n">
              <td colspan="7"><span class="esqueleto"></span></td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-if="store.lista?.length" class="mt-3 text-sm text-kairos-muted">
        Clique no nome para ver os clientes da carteira.
        <template v-if="store.semAcesso">{{ store.semAcesso }} {{ store.semAcesso === 1 ? 'consultor ainda não tem' : 'consultores ainda não têm' }} acesso ao sistema.</template>
      </p>
    </main>
  </div>
</template>

<style scoped>
.mono {
  font-family: var(--font-mono);
  font-size: 0.85rem;
}
.formulario {
  padding: 1.25rem;
  border: 1px solid var(--line);
  border-radius: 0.7rem;
  background: var(--black-soft);
}
.campos {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 20rem));
  gap: 1rem;
}
@media (max-width: 37.4375em) {
  .campos {
    grid-template-columns: 1fr;
  }
}

.placa {
  overflow-x: auto;
  border: 1px solid var(--line);
  border-radius: 0.7rem;
  background: var(--black-soft);
}
.tabela {
  width: 100%;
  border-collapse: collapse;
  font-size: 0.875rem;
}
.tabela th,
.tabela td {
  padding: 0.75rem 1.25rem;
  border-top: 1px solid var(--line);
  text-align: left;
  white-space: nowrap;
}
.tabela thead th {
  border-top: 0;
  font-size: 0.85rem;
  font-weight: 500;
  color: var(--muted);
}
.tabela .direita {
  text-align: right;
}
.tabela tbody tr:hover {
  background: rgba(255, 255, 255, 0.025);
}
.consultor {
  font-weight: 500;
}
.nome:hover {
  text-decoration: underline;
  text-underline-offset: 3px;
}
.sub {
  display: none;
  margin-top: 0.15rem;
  font-size: 0.85rem;
  font-weight: 400;
  color: var(--muted);
}
.acesso-celular {
  display: none;
}
.esqueleto {
  display: block;
  height: 1.25rem;
  border-radius: 0.25rem;
  background: rgba(255, 255, 255, 0.05);
  animation: pulsar 1.4s var(--ease-smooth) infinite alternate;
}
@keyframes pulsar {
  to {
    background: rgba(255, 255, 255, 0.09);
  }
}
/* Até 1139px as 7 colunas não cabem: contratos e sinais passam para a linha de baixo do nome. */
@media (max-width: 71.1875em) {
  .tabela .col-larga {
    display: none;
  }
  .sub {
    display: block;
  }
  .tabela .consultor {
    white-space: normal;
  }
}
@media (max-width: 37.4375em) {
  .tabela th,
  .tabela td {
    padding-inline: 1rem;
  }
  .tabela .col-acesso {
    display: none;
  }
  .acesso-celular {
    display: block;
    margin-top: 0.4rem;
    font-size: 0.85rem;
    font-weight: 400;
  }
}
@media (prefers-reduced-motion: reduce) {
  .esqueleto {
    animation: none;
  }
}
</style>
