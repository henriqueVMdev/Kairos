<script setup>
import { nextTick, reactive, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { LoaderCircle, X } from 'lucide-vue-next'
import { useClientesStore } from '../Stores/clientesStore.js'
import { useAuthStore } from '../Stores/authStore.js'
import { consultoresService } from '../services/consultoresService.js'

// Popup "Novo cliente", aberto pela tela /clientes. Cadastra UM cliente à mão (a planilha em /upload continua
// sendo o caminho para vários de uma vez). Usa o <dialog> nativo: ele já prende o foco, fecha com Esc e escurece o fundo.
const props = defineProps({ aberto: { type: Boolean, default: false } })
const emit = defineEmits(['fechar'])

const router = useRouter()
const store = useClientesStore()
const auth = useAuthStore()

const dialogo = ref(null)
const campoNome = ref(null)
const salvando = ref(false)

const vazio = () => ({
  codigo: '', nome: '', segmento: '', nivel: '', consultorId: '',
  email: '', telefone: '', faixaFaturamento: '', faturamento: '',
})
const form = reactive(vazio())
const erros = reactive({ nome: '', segmento: '', email: '', codigo: '', faturamento: '', geral: '' })

// Consultores para o campo "responsável". Se a lista não carregar, o formulário continua valendo:
// sem escolha, o backend usa o consultor de quem está logado.
const consultores = ref([])
async function carregarConsultores() {
  try {
    consultores.value = await consultoresService.resumo()
    const meu = consultores.value.find((c) => c.nome === auth.sessao?.consultor)
    if (meu && form.consultorId === '') form.consultorId = meu.id
  } catch {
    // sem lista: o campo fica só com "Eu mesmo"
  }
}

// Segmentos já usados na carteira + os padrões, para escrever igual ao que já existe.
const sugestoesSegmento = () => [...new Set(['Indústria', 'Comércio', 'Serviços', ...store.segmentos])]

// Abrir e fechar o <dialog> acompanha a propriedade "aberto" (o pai manda).
watch(
  () => props.aberto,
  (aberto) => {
    const d = dialogo.value
    if (!d) return
    if (aberto && !d.open) {
      Object.assign(form, vazio())
      Object.keys(erros).forEach((k) => (erros[k] = ''))
      d.showModal()
      carregarConsultores()
      nextTick(() => campoNome.value?.focus())
    } else if (!aberto && d.open) {
      d.close()
    }
  },
)

// Esc (evento "cancel") e clique no fundo escuro fecham; durante o salvamento, não.
function pedirFechar() {
  if (!salvando.value) emit('fechar')
}
function aoClicarNoFundo(evento) {
  if (evento.target === dialogo.value) pedirFechar()
}

const REGEX_EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/

function validar() {
  erros.nome = form.nome.trim() ? '' : 'Informe o nome.'
  erros.segmento = form.segmento.trim() ? '' : 'Informe o segmento.'
  // E-mail é opcional, mas, se preenchido, precisa ser válido.
  erros.email = !form.email.trim() || REGEX_EMAIL.test(form.email.trim()) ? '' : 'E-mail incompleto. Use o formato nome@dominio.com.'
  erros.faturamento = form.faturamento !== '' && Number(form.faturamento) < 0 ? 'Faturamento não pode ser negativo.' : ''
  erros.codigo = ''
  return !erros.nome && !erros.segmento && !erros.email && !erros.faturamento
}

// Leva o foco ao primeiro campo com erro (quem usa teclado ou leitor de tela chega direto na mensagem).
function focarPrimeiroErro() {
  const ordem = [['nome', 'n-nome'], ['segmento', 'n-seg'], ['email', 'n-email'], ['codigo', 'n-codigo'], ['faturamento', 'n-fat']]
  const primeiro = ordem.find(([campo]) => erros[campo])
  nextTick(() => document.getElementById(primeiro?.[1])?.focus())
}

async function salvar() {
  erros.geral = ''
  if (!validar()) {
    focarPrimeiroErro()
    return
  }
  salvando.value = true
  try {
    const id = await store.criarCliente({
      codigo: form.codigo.trim() || null,
      nome: form.nome.trim(),
      segmento: form.segmento.trim(),
      nivel: form.nivel || null,
      consultorId: form.consultorId === '' ? null : Number(form.consultorId),
      email: form.email.trim() || null,
      telefone: form.telefone.trim() || null,
      faixaFaturamento: form.faixaFaturamento.trim() || null,
      faturamento: form.faturamento === '' ? null : Number(form.faturamento),
    })
    emit('fechar')
    router.push(`/clientes/${id}`)
  } catch (e) {
    // 409 = código ou e-mail já usado por outro cliente: a mensagem vai para o campo certo.
    if (e.status === 409) {
      erros[/e-mail/i.test(e.message) ? 'email' : 'codigo'] = e.message
      focarPrimeiroErro()
    } else if (e.campos) {
      // Erros do Bean Validation, campo a campo.
      Object.entries(e.campos).forEach(([campo, msg]) => {
        if (campo in erros) erros[campo] = msg
      })
      erros.geral = e.message
      focarPrimeiroErro()
    } else erros.geral = e.message
  } finally {
    salvando.value = false
  }
}
</script>

<template>
  <dialog ref="dialogo" class="modal" aria-labelledby="t-novo-cliente" @cancel.prevent="pedirFechar" @click="aoClicarNoFundo">
    <form class="conteudo" novalidate @submit.prevent="salvar">
      <header class="topo">
        <h2 id="t-novo-cliente" class="text-lg font-medium">Novo cliente</h2>
        <button type="button" class="fechar" aria-label="Fechar" :disabled="salvando" @click="pedirFechar">
          <X class="size-4" aria-hidden="true" />
        </button>
      </header>
      <p class="mt-1 text-sm text-kairos-muted">
        Cadastre um cliente de cada vez. Para vários de uma vez, use
        <RouterLink to="/upload" class="underline underline-offset-4" @click="pedirFechar">a planilha</RouterLink>.
      </p>

      <div class="campos mt-4">
        <div class="largo">
          <label class="rotulo" for="n-nome">Nome</label>
          <input id="n-nome" ref="campoNome" v-model="form.nome" class="campo" autocomplete="off" :aria-invalid="!!erros.nome" aria-describedby="e-nome" />
          <p v-if="erros.nome" id="e-nome" class="erro-campo">{{ erros.nome }}</p>
        </div>

        <div>
          <label class="rotulo" for="n-seg">Segmento</label>
          <input id="n-seg" v-model="form.segmento" class="campo" list="segmentos-novo" autocomplete="off" :aria-invalid="!!erros.segmento" aria-describedby="e-seg" />
          <datalist id="segmentos-novo">
            <option v-for="s in sugestoesSegmento()" :key="s" :value="s"></option>
          </datalist>
          <p v-if="erros.segmento" id="e-seg" class="erro-campo">{{ erros.segmento }}</p>
        </div>
        <div>
          <label class="rotulo" for="n-nivel">Nível</label>
          <select id="n-nivel" v-model="form.nivel" class="campo">
            <option value="">Sem nível</option>
            <option v-for="n in ['A', 'B', 'C']" :key="n" :value="n">{{ n }}</option>
          </select>
        </div>

        <div>
          <label class="rotulo" for="n-consultor">Consultor responsável</label>
          <select id="n-consultor" v-model="form.consultorId" class="campo">
            <option value="">Eu mesmo</option>
            <option v-for="c in consultores" :key="c.id" :value="c.id">{{ c.nome }}</option>
          </select>
        </div>
        <div>
          <label class="rotulo" for="n-codigo">Código (opcional)</label>
          <input id="n-codigo" v-model="form.codigo" class="campo mono" autocomplete="off" placeholder="Em branco: o Kairós gera" :aria-invalid="!!erros.codigo" aria-describedby="e-codigo" />
          <p v-if="erros.codigo" id="e-codigo" class="erro-campo">{{ erros.codigo }}</p>
        </div>

        <div>
          <label class="rotulo" for="n-email">E-mail (opcional)</label>
          <input id="n-email" v-model="form.email" type="email" class="campo" autocomplete="off" :aria-invalid="!!erros.email" aria-describedby="e-email" />
          <p v-if="erros.email" id="e-email" class="erro-campo">{{ erros.email }}</p>
        </div>
        <div>
          <label class="rotulo" for="n-tel">Telefone (opcional)</label>
          <input id="n-tel" v-model="form.telefone" type="tel" class="campo" autocomplete="off" />
        </div>

        <div>
          <label class="rotulo" for="n-faixa">Faixa de faturamento (opcional)</label>
          <input id="n-faixa" v-model="form.faixaFaturamento" class="campo" autocomplete="off" placeholder="Ex.: 360 mil a 4,8 milhões" />
        </div>
        <div>
          <label class="rotulo" for="n-fat">Faturamento exato (R$, opcional)</label>
          <input id="n-fat" v-model="form.faturamento" type="number" min="0" step="0.01" inputmode="decimal" class="campo mono" :aria-invalid="!!erros.faturamento" aria-describedby="e-fat" />
          <p v-if="erros.faturamento" id="e-fat" class="erro-campo">{{ erros.faturamento }}</p>
        </div>
      </div>

      <p v-if="erros.geral" role="alert" class="erro-campo mt-4">{{ erros.geral }}</p>

      <div class="mt-5 flex flex-wrap gap-3">
        <button type="submit" class="botao-primario" :disabled="salvando">
          <LoaderCircle v-if="salvando" class="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
          {{ salvando ? 'Salvando…' : 'Cadastrar cliente' }}
        </button>
        <button type="button" class="botao-secundario" :disabled="salvando" @click="pedirFechar">Cancelar</button>
      </div>
    </form>
  </dialog>
</template>

<style scoped>
.mono {
  font-family: var(--font-mono);
  font-size: 0.85rem;
}
/* <dialog> nativo: fica no centro da tela, acima de tudo, e o ::backdrop escurece o resto. */
.modal {
  width: min(44rem, calc(100vw - 2rem));
  max-height: calc(100dvh - 2rem);
  margin: auto;
  padding: 0;
  overflow-y: auto;
  border: 1px solid var(--line);
  border-radius: 0.7rem;
  background: var(--black-soft);
  color: var(--white);
}
.modal::backdrop {
  background: rgba(0, 0, 0, 0.7);
}
.conteudo {
  padding: 1.25rem;
}
.topo {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}
.fechar {
  display: grid;
  place-items: center;
  width: 2rem;
  height: 2rem;
  border-radius: 0.25rem;
  color: var(--muted);
}
.fechar:hover:not(:disabled) {
  color: var(--white);
}
.campos {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 1rem;
}
.campos .largo {
  grid-column: 1 / -1;
}
@media (max-width: 37.4375em) {
  .campos {
    grid-template-columns: 1fr;
  }
  .conteudo {
    padding: 1rem;
  }
}
</style>
