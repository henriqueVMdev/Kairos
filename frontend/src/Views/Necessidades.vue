<script setup>
// Referência de necessidades por segmento e porte (GET/POST/PUT/DELETE /api/necessidades).
// O briefing da ficha do cliente usa esta lista para dizer o que falta para o negócio dele.
import { computed, onMounted, reactive, ref } from 'vue'
import { Pencil, Plus, RotateCw, LoaderCircle, Trash2 } from 'lucide-vue-next'
import AppHeader from '../Components/AppHeader.vue'
import { useNecessidadesStore } from '../Stores/necessidadesStore.js'
import { useClientesStore } from '../Stores/clientesStore.js'
import { useAuthStore } from '../Stores/authStore.js'

const store = useNecessidadesStore()
const clientes = useClientesStore()
const auth = useAuthStore()
onMounted(() => {
  store.carregar()
  // Os segmentos da carteira viram sugestões no campo Segmento.
  if (!clientes.lista) clientes.carregarLista()
})

// No banco, "*" = vale para todos os segmentos (Necessidade.TODOS no backend). Na tela, "Todos".
const TODOS = '*'
const ROTULO_TODOS = 'Todos'
const PORTES = [
  { valor: 'pequeno', nome: 'Pequeno (até R$ 4,8 mi/ano)' },
  { valor: 'medio', nome: 'Médio (até R$ 300 mi/ano)' },
  { valor: 'grande', nome: 'Grande' },
]
const PORTE_CURTO = { pequeno: 'Pequeno', medio: 'Médio', grande: 'Grande' }
const segmentoTexto = (s) => (s === TODOS ? ROTULO_TODOS : s)
const sugestoesSegmento = computed(() =>
  [...new Set([ROTULO_TODOS, ...clientes.segmentos, ...(store.lista ?? []).map((n) => segmentoTexto(n.segmento))])]
)

// ---------- formulário (criar e editar no mesmo) ----------
const VAZIO = { nome: '', segmento: ROTULO_TODOS, porteMinimo: 'pequeno', importancia: 'essencial', atendidaPor: '', motivo: '', pergunta: '' }
const aberto = ref(false)
const editandoId = ref(null) // null = nova
const form = reactive({ ...VAZIO })
const tentou = ref(false)
const salvando = ref(false)
const erroForm = ref('')

const faltando = computed(() =>
  ['nome', 'segmento', 'atendidaPor', 'motivo', 'pergunta'].filter((campo) => !String(form[campo]).trim())
)
const invalido = (campo) => tentou.value && faltando.value.includes(campo)

function abrir(n = null) {
  editandoId.value = n?.id ?? null
  Object.assign(form, n ? { ...n, segmento: segmentoTexto(n.segmento) } : VAZIO)
  tentou.value = false
  erroForm.value = ''
  aberto.value = true
}

async function salvar() {
  tentou.value = true
  if (faltando.value.length) return
  salvando.value = true
  erroForm.value = ''
  try {
    const segmento = form.segmento.trim()
    await store.salvar(editandoId.value, {
      nome: form.nome,
      segmento: segmento.toLowerCase() === ROTULO_TODOS.toLowerCase() ? TODOS : segmento,
      porteMinimo: form.porteMinimo,
      importancia: form.importancia,
      atendidaPor: form.atendidaPor,
      motivo: form.motivo,
      pergunta: form.pergunta,
    })
    aberto.value = false
  } catch (e) {
    erroForm.value = e.message
  } finally {
    salvando.value = false
  }
}

const erroLista = ref('')
async function excluir(n) {
  if (!window.confirm(`Excluir "${n.nome}"?\n\nO briefing dos clientes deixa de considerar esta necessidade.`)) return
  erroLista.value = ''
  try {
    await store.excluir(n.id)
  } catch (e) {
    erroLista.value = e.message
  }
}
</script>

<template>
  <div class="min-h-dvh bg-[var(--black)] text-kairos-white">
    <AppHeader />

    <main class="kairos-container pt-8 pb-16 sm:pt-10">
      <div class="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 class="text-[clamp(1.75rem,3.2vw,2.5rem)] leading-[1.1] font-medium tracking-[-0.035em]">Necessidades por segmento</h1>
          <p class="mt-2 max-w-[68ch] text-kairos-muted text-pretty">
            O que cada tipo de empresa precisa de telecom, por que precisa e que pergunta leva à conversa. O briefing na ficha
            do cliente compara esta lista com os serviços dele: o que falta e é <span class="text-kairos-white">essencial</span> aparece como risco.
          </p>
        </div>
        <button v-if="auth.podeEditar && store.lista && !aberto" type="button" class="botao-primario" @click="abrir()">
          <Plus class="size-4" aria-hidden="true" /> Nova necessidade
        </button>
      </div>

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

      <template v-else>
        <!-- Formulário: nova ou edição -->
        <form v-if="aberto" class="placa formulario mt-6" novalidate @submit.prevent="salvar">
          <h2 class="text-base font-medium">{{ editandoId == null ? 'Nova necessidade' : 'Editar necessidade' }}</h2>
          <div class="campos">
            <div class="col-span-2">
              <label for="n-nome" class="rotulo">Necessidade</label>
              <input id="n-nome" v-model="form.nome" class="campo" placeholder="Link de alta disponibilidade" :aria-invalid="invalido('nome')" />
            </div>
            <div>
              <label for="n-segmento" class="rotulo">Segmento</label>
              <input id="n-segmento" v-model="form.segmento" class="campo" list="n-segmentos" :aria-invalid="invalido('segmento')" />
              <datalist id="n-segmentos">
                <option v-for="s in sugestoesSegmento" :key="s" :value="s" />
              </datalist>
            </div>
            <div>
              <label for="n-porte" class="rotulo">Vale a partir do porte</label>
              <select id="n-porte" v-model="form.porteMinimo" class="campo">
                <option v-for="p in PORTES" :key="p.valor" :value="p.valor">{{ p.nome }}</option>
              </select>
            </div>
            <fieldset>
              <legend class="rotulo">Importância</legend>
              <div class="flex min-h-[2.5rem] items-center gap-5 text-sm">
                <label class="flex items-center gap-2"><input v-model="form.importancia" type="radio" value="essencial" /> Essencial</label>
                <label class="flex items-center gap-2"><input v-model="form.importancia" type="radio" value="recomendado" /> Recomendado</label>
              </div>
            </fieldset>
            <div class="col-span-3">
              <label for="n-servicos" class="rotulo">Serviços que atendem (separe por ponto e vírgula)</label>
              <input
                id="n-servicos"
                v-model="form.atendidaPor"
                class="campo"
                placeholder="Link dedicado; Internet banda larga"
                aria-describedby="n-servicos-ajuda"
                :aria-invalid="invalido('atendidaPor')"
              />
              <p id="n-servicos-ajuda" class="mt-1 text-xs text-kairos-muted">Mesmos nomes da coluna Serviços da planilha. Basta o cliente ter um deles.</p>
            </div>
            <div class="col-span-2">
              <label for="n-motivo" class="rotulo">Por que importa para o negócio do cliente</label>
              <textarea id="n-motivo" v-model="form.motivo" class="campo area" maxlength="500" rows="3" :aria-invalid="invalido('motivo')"></textarea>
            </div>
            <div class="col-span-2">
              <label for="n-pergunta" class="rotulo">Pergunta para a conversa</label>
              <textarea id="n-pergunta" v-model="form.pergunta" class="campo area" maxlength="300" rows="3" :aria-invalid="invalido('pergunta')"></textarea>
            </div>
          </div>
          <div class="flex flex-wrap items-center gap-3">
            <button type="submit" class="botao-primario" :disabled="salvando">
              <LoaderCircle v-if="salvando" class="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
              Salvar
            </button>
            <button type="button" class="botao-secundario" @click="aberto = false">Cancelar</button>
            <p v-if="tentou && faltando.length" class="text-sm text-kairos-blush">Preencha os campos em destaque.</p>
            <p v-else-if="erroForm" role="alert" class="text-sm text-kairos-blush">{{ erroForm }}</p>
          </div>
        </form>

        <p v-if="store.iniciais" class="mt-6 text-sm text-kairos-muted">
          <span class="text-kairos-white">{{ store.iniciais }}</span>
          {{ store.iniciais === 1 ? 'necessidade ainda é a referência inicial' : 'necessidades ainda são a referência inicial' }} do Kairós.
          Revise com a empresa: ao editar, ela passa a ser da empresa.
        </p>
        <p v-if="erroLista" role="alert" class="mt-3 text-sm text-kairos-blush">{{ erroLista }}</p>

        <div class="placa mt-3" :aria-busy="!store.lista">
          <table class="tabela">
            <thead>
              <tr>
                <th scope="col">Necessidade</th>
                <th scope="col" class="col-media">Segmento</th>
                <th scope="col" class="col-larga">Porte</th>
                <th scope="col" class="col-larga">Atendida por</th>
                <th v-if="auth.podeEditar" scope="col" class="col-acoes"><span class="sr-only">Ações</span></th>
              </tr>
            </thead>
            <tbody v-if="store.lista">
              <tr v-for="n in store.lista" :key="n.id">
                <th scope="row">
                  <span class="font-medium">{{ n.nome }}</span>
                  <span class="etiqueta" :class="{ essencial: n.importancia === 'essencial' }">{{ n.importancia }}</span>
                  <span v-if="n.referenciaInicial" class="etiqueta">referência inicial</span>
                  <span class="mt-1 block text-sm font-normal text-kairos-muted text-pretty">{{ n.motivo }}</span>
                  <!-- Em telas estreitas as colunas Segmento e Porte somem; a informação desce para cá. -->
                  <span class="so-celular mt-1 text-sm font-normal">
                    {{ segmentoTexto(n.segmento) }} · a partir de {{ PORTE_CURTO[n.porteMinimo]?.toLowerCase() }}
                  </span>
                </th>
                <td class="col-media">{{ segmentoTexto(n.segmento) }}</td>
                <td class="col-larga text-kairos-muted">a partir de {{ PORTE_CURTO[n.porteMinimo]?.toLowerCase() }}</td>
                <td class="col-larga text-kairos-muted">{{ n.atendidaPor.split(';').map((s) => s.trim()).join(' ou ') }}</td>
                <td v-if="auth.podeEditar" class="acoes">
                  <button type="button" class="icone" :aria-label="`Editar ${n.nome}`" @click="abrir(n)">
                    <Pencil class="size-4" aria-hidden="true" />
                  </button>
                  <button type="button" class="icone perigo" :aria-label="`Excluir ${n.nome}`" @click="excluir(n)">
                    <Trash2 class="size-4" aria-hidden="true" />
                  </button>
                </td>
              </tr>
              <tr v-if="!store.lista.length">
                <td colspan="5" class="text-kairos-muted">Nenhuma necessidade cadastrada. Sem elas, o briefing mostra só o perfil e o roteiro.</td>
              </tr>
            </tbody>
            <tbody v-else aria-hidden="true">
              <tr v-for="n in 6" :key="n"><td colspan="5"><span class="esqueleto"></span></td></tr>
            </tbody>
          </table>
        </div>
      </template>
    </main>
  </div>
</template>

<style scoped>
/* position: relative segura o "Ações" sr-only (position: absolute) dentro da placa;
   sem isso ele escapava da rolagem da tabela e alargava a página no celular. */
.placa {
  position: relative;
  overflow-x: auto;
  border: 1px solid var(--line);
  border-radius: 0.7rem;
  background: var(--black-soft);
}
.formulario {
  display: grid;
  gap: 1.25rem;
  padding: 1.5rem;
}
.campos {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 1rem;
}
.campos .col-span-2 {
  grid-column: span 2;
}
.campos .col-span-3 {
  grid-column: span 3;
}
.area {
  min-height: 5rem;
  resize: vertical;
}
input[type='radio'] {
  accent-color: var(--white);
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
  vertical-align: top;
}
.tabela thead th {
  border-top: 0;
  font-size: 0.85rem;
  font-weight: 500;
  color: var(--muted);
}
.tabela tbody th {
  font-weight: 400;
  max-width: 44rem;
}
.etiqueta {
  margin-left: 0.5rem;
  padding: 0.1rem 0.4rem;
  border: 1px solid var(--line);
  border-radius: 0.25rem;
  font-size: 0.72rem;
  color: var(--muted);
  white-space: nowrap;
}
.etiqueta.essencial {
  border-color: rgba(254, 200, 200, 0.4);
  color: var(--blush);
}
.acoes {
  white-space: nowrap;
  text-align: right;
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
.icone:hover {
  color: var(--white);
  background: rgba(255, 255, 255, 0.04);
}
.icone.perigo:hover {
  color: var(--blush);
}
.so-celular {
  display: none;
}
.esqueleto {
  display: block;
  height: 2.5rem;
  border-radius: 0.25rem;
  background: rgba(255, 255, 255, 0.05);
}
@media (max-width: 56.1875em) {
  .campos {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .campos .col-span-3 {
    grid-column: span 2;
  }
  .col-larga,
  .col-media {
    display: none;
  }
  .so-celular {
    display: block;
  }
}
@media (max-width: 37.4375em) {
  /* Editar e excluir um embaixo do outro: lado a lado, o excluir saía da tela. */
  .acoes {
    width: 2.5rem;
    padding-inline-start: 0;
    white-space: normal;
  }
  .campos {
    grid-template-columns: 1fr;
  }
  .campos .col-span-2,
  .campos .col-span-3 {
    grid-column: auto;
  }
  .tabela th,
  .tabela td {
    padding-inline: 0.85rem;
  }
  /* Layout fixo: a coluna de ações tem largura certa e a da necessidade fica com o resto. No automático
     a tabela passava da placa e os botões de editar e excluir ficavam escondidos à direita. */
  .tabela {
    table-layout: fixed;
  }
  .tabela .col-acoes {
    width: 3.35rem;
  }
  .tabela .acoes {
    padding-inline: 0 0.85rem;
  }
  /* Nome numa linha, etiquetas na seguinte: com margem à esquerda, a etiqueta que quebrava de linha
     saía da placa em 320px. */
  .tabela tbody th > .font-medium {
    display: block;
  }
  .etiqueta {
    display: inline-block;
    margin: 0.3rem 0.35rem 0 0;
  }
}
</style>
