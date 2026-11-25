<script setup>
// Atendimento na ficha do cliente: o briefing para preparar a conversa (GET /api/clientes/{id}/briefing)
// e o registro do que foi conversado (GET/POST /api/clientes/{id}/atendimentos).
// O estado fica aqui mesmo (sem store): só esta parte da ficha usa esses dados.
import { computed, reactive, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { Check, LoaderCircle, RotateCw, Trash2 } from 'lucide-vue-next'
import { api } from '../lib/api.js'
import { useAuthStore } from '../Stores/authStore.js'

const props = defineProps({ clienteId: { type: Number, required: true } })
const auth = useAuthStore()

const briefing = ref(null)
const atendimentos = ref(null)
const erro = ref('')

// Carrega os dois ao mesmo tempo. silencioso = depois de gravar, sem esqueleto (a tela não pisca).
async function carregar({ silencioso = false } = {}) {
  if (!silencioso) {
    briefing.value = null
    atendimentos.value = null
  }
  erro.value = ''
  try {
    const [b, lista] = await Promise.all([
      api(`/clientes/${props.clienteId}/briefing`),
      api(`/clientes/${props.clienteId}/atendimentos`),
    ])
    briefing.value = b
    atendimentos.value = lista
  } catch (e) {
    erro.value = e.message
  }
}
watch(() => props.clienteId, () => carregar(), { immediate: true })

// ---------- formatação ----------
const dataLonga = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric' })
const dia = (iso) => (iso ? dataLonga.format(new Date(`${iso}T12:00:00`)) : '')
// Hoje no fuso do navegador (toISOString usaria UTC: depois das 21h no Brasil já seria "amanhã").
const hojeISO = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

// Pontos do roteiro que são risco para o cliente ganham o ponto rosa (o sinal do Kairós).
const URGENTES = ['retomar', 'risco', 'destravar']
const IMPORTANCIA = { essencial: 'essencial', recomendado: 'recomendado' }

// Texto da necessidade numa string só (vários <template> seguidos perdem o espaço entre as frases).
const explicacao = (n) =>
  (n.atendida ? `Atendida por ${n.servicoDoCliente}.` : `${n.motivo} Solução: ${n.atendidaPor.join(' ou ')}.`) +
  (n.totalPares ? ` ${n.paresComServico} de ${n.totalPares} empresas parecidas têm.` : '')

const faltando = computed(() => (briefing.value?.necessidades ?? []).filter((n) => !n.atendida))
const atendidas = computed(() => (briefing.value?.necessidades ?? []).filter((n) => n.atendida))

// ---------- registrar atendimento ----------
const LIMITE_RESUMO = 1000
const LIMITE_PASSO = 255
const form = reactive({ resumo: '', proximoPasso: '', retornoEm: '' })
const enviando = ref(false)
const erroForm = ref('')
const tentou = ref(false) // só marca o campo vazio depois da primeira tentativa de salvar
const resumoInvalido = computed(() => tentou.value && !form.resumo.trim())

async function registrar() {
  tentou.value = true
  if (!form.resumo.trim()) return
  enviando.value = true
  erroForm.value = ''
  try {
    await api(`/clientes/${props.clienteId}/atendimentos`, {
      method: 'POST',
      body: { resumo: form.resumo, proximoPasso: form.proximoPasso || null, retornoEm: form.retornoEm || null },
    })
    Object.assign(form, { resumo: '', proximoPasso: '', retornoEm: '' })
    tentou.value = false
    // O roteiro do briefing muda: o próximo passo combinado vira o primeiro ponto ("Retomar o combinado").
    await carregar({ silencioso: true })
  } catch (e) {
    erroForm.value = e.message
  } finally {
    enviando.value = false
  }
}

// ---------- retorno feito / excluir ----------
const ocupado = ref(null) // id do atendimento sendo alterado
const erroLista = ref('')

async function alterar(id, acao) {
  ocupado.value = id
  erroLista.value = ''
  try {
    await acao()
    await carregar({ silencioso: true })
  } catch (e) {
    erroLista.value = e.message
  } finally {
    ocupado.value = null
  }
}

const marcarRetorno = (a) =>
  alterar(a.id, () => api(`/atendimentos/${a.id}/retorno`, { method: 'PATCH', body: { feito: !a.retornoFeito } }))

function excluir(a) {
  // confirm(): excluir não tem volta, então sempre pergunta antes (mesmo padrão do resto da ficha).
  if (!window.confirm(`Excluir o atendimento de ${dia(a.data)}?\n\nIsso não pode ser desfeito.`)) return
  alterar(a.id, () => api(`/atendimentos/${a.id}`, { method: 'DELETE' }))
}
</script>

<template>
  <section class="atendimento" aria-label="Atendimento ao cliente">
    <div v-if="erro" role="alert" class="falha">
      <p class="text-sm text-kairos-blush">{{ erro }}</p>
      <button type="button" class="botao-secundario" @click="carregar()">
        <RotateCw class="size-4" aria-hidden="true" /> Tentar de novo
      </button>
    </div>

    <div v-else class="colunas">
      <!-- Briefing: preparar a conversa -->
      <div class="coluna-briefing" :aria-busy="!briefing">
        <header class="topo">
          <h2 id="t-briefing">Preparar a conversa</h2>
          <p v-if="briefing?.perfil.porteNome" class="mono text-kairos-muted">{{ briefing.perfil.porteNome }}</p>
        </header>

        <template v-if="briefing">
          <p class="max-w-[72ch] text-sm text-pretty">{{ briefing.perfil.resumo }}</p>

          <h3 class="subtitulo">Roteiro</h3>
          <ol class="roteiro">
            <li v-for="(p, i) in briefing.roteiro" :key="i">
              <span class="mono numero" aria-hidden="true">{{ i + 1 }}</span>
              <div class="min-w-0">
                <p class="flex items-center gap-2 font-medium">
                  <span class="ponto" :class="{ sinal: URGENTES.includes(p.tipo) }" aria-hidden="true"></span>
                  {{ p.titulo }}
                </p>
                <p class="mt-1 text-sm text-pretty">{{ p.fala }}</p>
                <p class="mt-1 text-sm text-kairos-muted text-pretty">{{ p.porque }}</p>
              </div>
            </li>
          </ol>

          <div class="subtitulo flex flex-wrap items-baseline justify-between gap-2">
            <h3>Necessidades do negócio</h3>
            <p class="text-sm text-kairos-muted">
              <template v-if="briefing.essenciais">
                <span :class="briefing.essenciaisFaltando ? 'text-kairos-blush' : 'text-kairos-white'">
                  {{ briefing.essenciaisFaltando }} de {{ briefing.essenciais }}
                </span>
                {{ briefing.essenciais === 1 ? 'essencial faltando' : 'essenciais faltando' }}
              </template>
            </p>
          </div>
          <ul v-if="briefing.necessidades.length" class="necessidades">
            <li v-for="n in [...faltando, ...atendidas]" :key="n.id">
              <div class="min-w-0">
                <p class="font-medium">
                  {{ n.nome }}
                  <span class="etiqueta">{{ IMPORTANCIA[n.importancia] ?? n.importancia }}</span>
                </p>
                <p class="mt-1 text-sm text-kairos-muted text-pretty">{{ explicacao(n) }}</p>
              </div>
              <p class="estado" :class="{ falta: !n.atendida && n.importancia === 'essencial' }">
                <template v-if="n.atendida"><Check class="size-3.5" aria-hidden="true" /> tem</template>
                <template v-else>falta</template>
              </p>
            </li>
          </ul>
          <p v-else class="text-sm text-kairos-muted">Nenhuma necessidade da referência vale para este segmento e porte.</p>
          <p class="mt-3 text-sm text-kairos-muted">
            As necessidades vêm da <RouterLink to="/necessidades" class="link-acao">referência por segmento e porte</RouterLink>,
            que a empresa pode ajustar.
          </p>
        </template>
        <div v-else aria-hidden="true">
          <span class="esq h-10"></span><span v-for="n in 3" :key="n" class="esq mt-3 h-14"></span>
        </div>
      </div>

      <!-- Atendimentos: registrar e histórico -->
      <div class="coluna-atendimentos" :aria-busy="!atendimentos">
        <header class="topo">
          <h2 id="t-atendimentos">Atendimentos</h2>
          <span v-if="atendimentos" class="mono text-kairos-muted">{{ atendimentos.length }}</span>
        </header>

        <form v-if="auth.podeEditar" class="registro" novalidate @submit.prevent="registrar">
          <div>
            <label for="at-resumo" class="rotulo">O que foi conversado</label>
            <textarea
              id="at-resumo"
              v-model="form.resumo"
              class="campo area"
              rows="3"
              :maxlength="LIMITE_RESUMO"
              :aria-invalid="resumoInvalido"
              :aria-describedby="resumoInvalido ? 'at-resumo-erro' : undefined"
            ></textarea>
            <p v-if="resumoInvalido" id="at-resumo-erro" class="erro-campo">Escreva o que foi conversado.</p>
          </div>
          <div>
            <label for="at-passo" class="rotulo">Próximo passo (opcional)</label>
            <input id="at-passo" v-model="form.proximoPasso" class="campo" :maxlength="LIMITE_PASSO" />
          </div>
          <div class="flex flex-wrap items-end gap-3">
            <div class="min-w-[10rem] flex-1">
              <label for="at-retorno" class="rotulo">Retornar em (opcional)</label>
              <input id="at-retorno" v-model="form.retornoEm" type="date" class="campo" :min="hojeISO()" />
            </div>
            <button type="submit" class="botao-primario" :disabled="enviando">
              <LoaderCircle v-if="enviando" class="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
              Registrar
            </button>
          </div>
          <p v-if="erroForm" role="alert" class="text-sm text-kairos-blush">{{ erroForm }}</p>
        </form>

        <p v-if="erroLista" role="alert" class="mt-4 text-sm text-kairos-blush">{{ erroLista }}</p>
        <ol v-if="atendimentos?.length" class="historico">
          <li v-for="a in atendimentos" :key="a.id">
            <p class="mono text-kairos-muted">{{ dia(a.data) }} · {{ a.autor }}</p>
            <p class="mt-1 text-sm whitespace-pre-line text-pretty">{{ a.resumo }}</p>
            <p v-if="a.proximoPasso" class="mt-1 text-sm"><span class="text-kairos-muted">Próximo passo:</span> {{ a.proximoPasso }}</p>
            <div v-if="a.retornoEm || auth.podeEditar" class="acoes">
              <p v-if="a.retornoEm" class="text-sm" :class="a.atrasado ? 'text-kairos-blush' : 'text-kairos-muted'">
                Retorno {{ a.retornoFeito ? 'feito' : a.atrasado ? 'atrasado' : 'em' }} {{ a.retornoFeito ? '' : dia(a.retornoEm) }}
              </p>
              <div v-if="auth.podeEditar" class="ml-auto flex items-center gap-1">
                <button
                  v-if="a.retornoEm"
                  type="button"
                  class="botao-secundario"
                  :disabled="ocupado === a.id"
                  @click="marcarRetorno(a)"
                >
                  {{ a.retornoFeito ? 'Reabrir retorno' : 'Retorno feito' }}
                </button>
                <button
                  type="button"
                  class="icone"
                  :disabled="ocupado === a.id"
                  :aria-label="`Excluir atendimento de ${dia(a.data)}`"
                  @click="excluir(a)"
                >
                  <Trash2 class="size-4" aria-hidden="true" />
                </button>
              </div>
            </div>
          </li>
        </ol>
        <p v-else-if="atendimentos" class="mt-4 text-sm text-kairos-muted">Nenhum atendimento registrado ainda.</p>
        <div v-else aria-hidden="true"><span v-for="n in 2" :key="n" class="esq mt-3 h-16"></span></div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.colunas {
  display: grid;
  grid-template-columns: minmax(0, 7fr) minmax(0, 5fr);
  gap: 2.5rem;
}
.falha {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}
.coluna-atendimentos {
  padding-left: 2.5rem;
  border-left: 1px solid var(--line);
}
.mono {
  font-family: var(--font-mono);
  font-size: 0.85rem;
}
.topo {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem 1rem;
  margin-bottom: 1.25rem;
}
.topo h2 {
  font-size: 1rem;
  font-weight: 500;
}
.subtitulo {
  margin-top: 1.75rem;
  margin-bottom: 0.75rem;
}
.subtitulo,
.subtitulo h3 {
  font-size: 0.85rem;
  font-weight: 500;
  color: var(--muted);
}

/* Roteiro: número em mono à esquerda, como uma pauta. */
.roteiro {
  display: grid;
}
.roteiro li {
  display: grid;
  grid-template-columns: 1.75rem minmax(0, 1fr);
  padding-block: 0.85rem;
  border-top: 1px solid var(--line);
}
.roteiro li:first-child {
  padding-top: 0;
  border-top: 0;
}
.numero {
  color: var(--muted);
}
.ponto {
  display: inline-block;
  flex-shrink: 0;
  width: 0.45rem;
  height: 0.45rem;
  border-radius: 50%;
  background: var(--muted);
}
.ponto.sinal {
  background: var(--blush);
}

.necessidades li {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
  padding-block: 0.75rem;
  border-top: 1px solid var(--line);
}
.etiqueta {
  margin-left: 0.4rem;
  padding: 0.1rem 0.4rem;
  border: 1px solid var(--line);
  border-radius: 0.25rem;
  font-size: 0.72rem;
  font-weight: 400;
  color: var(--muted);
  white-space: nowrap;
}
.estado {
  display: inline-flex;
  align-items: center;
  gap: 0.3rem;
  flex-shrink: 0;
  font-size: 0.85rem;
  color: var(--muted);
}
.estado.falta {
  color: var(--blush);
}

.registro {
  display: grid;
  gap: 0.9rem;
}
.area {
  min-height: 5.5rem;
  resize: vertical;
}
.historico {
  display: grid;
  margin-top: 1.5rem;
}
.historico li {
  padding-block: 0.9rem;
  border-top: 1px solid var(--line);
}
.acoes {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem;
  margin-top: 0.6rem;
}
.icone {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 2.5rem;
  height: 2.5rem;
  border-radius: 0.25rem;
  color: var(--muted);
  transition: color 0.2s var(--ease-out), background-color 0.2s var(--ease-out);
}
.icone:hover:not(:disabled) {
  color: var(--blush);
  background: rgba(255, 255, 255, 0.04);
}
.icone:disabled {
  opacity: 0.45;
}
.esq {
  display: block;
  border-radius: 0.25rem;
  background: rgba(255, 255, 255, 0.05);
}

@media (max-width: 68.6875em) {
  .colunas {
    grid-template-columns: minmax(0, 1fr);
  }
  .coluna-atendimentos {
    padding-top: 1.75rem;
    padding-left: 0;
    border-top: 1px solid var(--line);
    border-left: 0;
  }
}
</style>
