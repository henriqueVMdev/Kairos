<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { RotateCw, LoaderCircle } from 'lucide-vue-next'
import AppHeader from '../Components/AppHeader.vue'
import { usePrecosStore } from '../Stores/precosStore.js'
import { useAuthStore } from '../Stores/authStore.js'

const store = usePrecosStore()
const auth = useAuthStore()
onMounted(() => store.carregar())

const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', maximumFractionDigits: 2 })

// Rascunho editável: nome -> texto do campo. Só vira pedido ao servidor no "Salvar".
const rascunho = reactive({})
watch(
  () => store.lista,
  (lista) => {
    for (const k of Object.keys(rascunho)) delete rascunho[k]
    for (const p of lista ?? []) rascunho[p.nome] = p.valorMensal == null ? '' : String(p.valorMensal).replace('.', ',')
  },
  { immediate: true }
)

// "1.800,50" -> 1800.5 ; "" -> null ; texto inválido -> NaN
const paraNumero = (texto) => {
  const limpo = String(texto).trim().replace(/[R$\s.]/g, '').replace(',', '.')
  return limpo === '' ? null : Number(limpo)
}
const invalido = (nome) => {
  const n = paraNumero(rascunho[nome])
  return n !== null && (Number.isNaN(n) || n < 0)
}
const alterados = computed(() =>
  (store.lista ?? [])
    .filter((p) => !invalido(p.nome) && paraNumero(rascunho[p.nome]) !== p.valorMensal)
    .map((p) => ({ nome: p.nome, valorMensal: paraNumero(rascunho[p.nome]) }))
)
const temInvalido = computed(() => (store.lista ?? []).some((p) => invalido(p.nome)))

const salvando = ref(false)
const aviso = ref({ texto: '', erro: false })
async function salvar() {
  salvando.value = true
  aviso.value = { texto: '', erro: false }
  try {
    const quantos = alterados.value.length
    await store.salvar(alterados.value)
    aviso.value = { texto: `${quantos} ${quantos === 1 ? 'preço salvo' : 'preços salvos'}. A receita estimada da carteira foi recalculada.`, erro: false }
  } catch (e) {
    aviso.value = { texto: e.message, erro: true }
  } finally {
    salvando.value = false
  }
}
</script>

<template>
  <div class="min-h-dvh bg-[var(--black)] text-kairos-white [font-variant-numeric:tabular-nums]">
    <AppHeader />

    <main class="kairos-container pt-8 pb-16 sm:pt-10">
      <h1 class="text-[clamp(1.75rem,3.2vw,2.5rem)] leading-[1.1] font-medium tracking-[-0.035em]">Preços dos serviços</h1>
      <p class="mt-2 max-w-[68ch] text-kairos-muted text-pretty">
        A planilha da empresa lista os serviços de cada cliente, mas não o preço. Quando ela não traz a coluna
        <span class="text-kairos-white">Valor mensal</span>, a receita do cliente é estimada somando o preço mensal de cada serviço dele.
        Clientes com contrato cadastrado à mão usam os contratos.
      </p>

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
        <h2 class="text-xl font-medium">Nenhum serviço ainda</h2>
        <p class="mt-2 max-w-[52ch] text-kairos-muted">Os serviços aparecem aqui depois do primeiro envio de planilha.</p>
        <RouterLink to="/upload" class="botao-primario mt-6">Enviar planilha</RouterLink>
      </section>

      <form v-else class="mt-6" novalidate @submit.prevent="salvar">
        <p v-if="store.lista" class="text-sm text-kairos-muted">
          <template v-if="store.semPreco">
            <span class="text-kairos-white">{{ store.semPreco }}</span> {{ store.semPreco === 1 ? 'serviço sem preço' : 'serviços sem preço' }}: não entram na receita estimada.
          </template>
          <template v-if="store.deExemplo">
            {{ store.deExemplo }} {{ store.deExemplo === 1 ? 'preço é' : 'preços são' }} de demonstração; troque pelos preços reais.
          </template>
        </p>

        <div class="placa mt-3" :aria-busy="store.carregando && !store.lista">
          <table class="tabela">
            <thead>
              <tr>
                <th scope="col">Serviço</th>
                <th scope="col" class="direita col-larga">Clientes</th>
                <th scope="col" class="direita">Preço mensal</th>
              </tr>
            </thead>
            <tbody v-if="store.lista">
              <tr v-for="p in store.lista" :key="p.nome">
                <th scope="row" class="font-medium">
                  {{ p.nome }}
                  <span v-if="p.valorMensal == null" class="etiqueta">sem preço</span>
                  <span v-else-if="p.exemplo" class="etiqueta">demonstração</span>
                  <!-- no celular a coluna Clientes some e o número vem aqui, para o campo de preço caber -->
                  <span class="sub">{{ p.clientes }} {{ p.clientes === 1 ? 'cliente' : 'clientes' }}</span>
                </th>
                <td class="direita mono text-kairos-muted col-larga">{{ p.clientes }}</td>
                <td class="direita">
                  <label class="preco">
                    <span class="sr-only">Preço mensal de {{ p.nome }}</span>
                    <span aria-hidden="true" class="text-kairos-muted">R$</span>
                    <input
                      v-model="rascunho[p.nome]"
                      class="campo mono"
                      inputmode="decimal"
                      placeholder="0,00"
                      :disabled="!auth.podeEditar"
                      :aria-invalid="invalido(p.nome)"
                    />
                  </label>
                </td>
              </tr>
            </tbody>
            <tbody v-else aria-hidden="true">
              <tr v-for="n in 5" :key="n"><td colspan="3"><span class="esqueleto"></span></td></tr>
            </tbody>
          </table>
        </div>

        <div v-if="auth.podeEditar && store.lista" class="mt-4 flex flex-wrap items-center gap-4">
          <button type="submit" class="botao-primario" :disabled="!alterados.length || temInvalido || salvando">
            <LoaderCircle v-if="salvando" class="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
            {{ alterados.length ? `Salvar ${alterados.length} ${alterados.length === 1 ? 'preço' : 'preços'}` : 'Salvar' }}
          </button>
          <p v-if="temInvalido" class="text-sm text-kairos-blush">Corrija os preços em destaque: use números como 1.800 ou 450,50.</p>
          <p v-else-if="aviso.texto" role="status" class="text-sm" :class="aviso.erro ? 'text-kairos-blush' : 'text-kairos-muted'">{{ aviso.texto }}</p>
        </div>
      </form>
    </main>
  </div>
</template>

<style scoped>
.mono {
  font-family: var(--font-mono);
  font-size: 0.85rem;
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
  padding: 0.6rem 1.25rem;
  border-top: 1px solid var(--line);
  text-align: left;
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
.etiqueta {
  margin-left: 0.5rem;
  padding: 0.1rem 0.4rem;
  border: 1px solid var(--line);
  border-radius: 0.25rem;
  font-size: 0.72rem;
  font-weight: 400;
  color: var(--muted);
  white-space: nowrap;
}
.preco {
  display: inline-flex;
  align-items: center;
  justify-content: flex-end;
  gap: 0.5rem;
}
.preco .campo {
  width: 8.5rem;
  min-height: 2.5rem;
  text-align: right;
}
.esqueleto {
  display: block;
  height: 1.5rem;
  border-radius: 0.25rem;
  background: rgba(255, 255, 255, 0.05);
}
.sub {
  display: none;
  margin-top: 0.15rem;
  font-size: 0.8rem;
  font-weight: 400;
  color: var(--muted);
}
@media (max-width: 37.4375em) {
  .tabela th,
  .tabela td {
    padding-inline: 0.85rem;
  }
  .tabela .col-larga {
    display: none;
  }
  .sub {
    display: block;
  }
  .preco {
    gap: 0.35rem;
  }
  .preco .campo {
    width: 6rem;
  }
}
</style>
