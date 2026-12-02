<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { Search, Upload as UploadIcon, Plus, RotateCw, ChevronLeft, ChevronRight, X } from 'lucide-vue-next'
import AppHeader from '../Components/AppHeader.vue'
import ClienteNovoModal from '../Components/ClienteNovoModal.vue'
import { useClientesStore } from '../Stores/clientesStore.js'
import { useAuthStore } from '../Stores/authStore.js'

const store = useClientesStore()
const auth = useAuthStore()
// Popup "Novo cliente" (só CONSULTOR cadastra: o backend recusa com 403 de qualquer jeito).
const novoAberto = ref(false)
onMounted(() => {
  if (!store.lista) store.carregarLista()
})

const POR_PAGINA = 25
const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', maximumFractionDigits: 0 })
// Faturamento exato quando existe; senão, a faixa da planilha.
const faturamentoTexto = (c) => (c.faturamento != null ? moeda.format(c.faturamento) : c.faixaFaturamento ?? '—')

const total = computed(() => store.filtrados.length)
const totalPaginas = computed(() => Math.max(1, Math.ceil(total.value / POR_PAGINA)))
const pagina = computed(() => store.filtrados.slice(store.pagina * POR_PAGINA, (store.pagina + 1) * POR_PAGINA))
const filtrando = computed(() => store.filtros.busca || store.filtros.nivel || store.filtros.segmento)

watch(() => ({ ...store.filtros }), () => (store.pagina = 0))
watch(totalPaginas, (n) => {
  if (store.pagina >= n) store.pagina = n - 1
})

function limparFiltros() {
  Object.assign(store.filtros, { busca: '', nivel: '', segmento: '' })
}
</script>

<template>
  <div class="min-h-dvh bg-[var(--black)] text-kairos-white [font-variant-numeric:tabular-nums]">
    <AppHeader />

    <main class="kairos-container pt-8 pb-16 sm:pt-10">
      <div class="flex flex-wrap items-end justify-between gap-4">
        <h1 class="text-[clamp(1.75rem,3.2vw,2.5rem)] leading-[1.1] font-medium tracking-[-0.035em]">
          Clientes
          <span v-if="store.lista" class="ml-2 font-mono text-[1.3rem] font-normal text-kairos-muted">
            {{ filtrando ? `${total} de ${store.lista.length}` : store.lista.length }}
          </span>
        </h1>
        <div class="flex flex-wrap gap-2">
          <RouterLink to="/upload" class="botao-secundario">
            <UploadIcon class="size-4" aria-hidden="true" /> Enviar planilha
          </RouterLink>
          <button v-if="auth.podeEditar" type="button" class="botao-primario" @click="novoAberto = true">
            <Plus class="size-4" aria-hidden="true" /> Novo cliente
          </button>
        </div>
      </div>

      <div
        v-if="store.erroLista"
        role="alert"
        class="mt-6 flex flex-wrap items-center justify-between gap-4 rounded-[0.7rem] border border-kairos-blush/40 bg-kairos-blush/[0.06] px-5 py-4"
      >
        <p class="text-sm text-kairos-blush">{{ store.erroLista }}</p>
        <button type="button" class="botao-secundario" :disabled="store.carregandoLista" @click="store.carregarLista()">
          <RotateCw class="size-4" aria-hidden="true" /> Tentar de novo
        </button>
      </div>

      <section
        v-else-if="store.lista && !store.lista.length"
        class="mt-8 rounded-[0.7rem] border border-[var(--line)] bg-[var(--black-soft)] p-[clamp(2rem,6vw,4rem)]"
      >
        <h2 class="text-xl font-medium">Nenhum cliente na carteira ainda</h2>
        <p class="mt-2 max-w-[52ch] text-kairos-muted">Os clientes aparecem aqui depois que a primeira planilha é enviada ou que você cadastra um.</p>
        <div class="mt-6 flex flex-wrap gap-2">
          <RouterLink to="/upload" class="botao-primario">
            <UploadIcon class="size-4" aria-hidden="true" /> Enviar a primeira planilha
          </RouterLink>
          <button v-if="auth.podeEditar" type="button" class="botao-secundario" @click="novoAberto = true">
            <Plus class="size-4" aria-hidden="true" /> Cadastrar um cliente
          </button>
        </div>
      </section>

      <template v-else>
        <!-- Filtros -->
        <div class="filtros mt-6" role="search">
          <label class="busca">
            <span class="sr-only">Buscar cliente por nome, código ou consultor</span>
            <Search class="size-4 text-kairos-muted" aria-hidden="true" />
            <input v-model="store.filtros.busca" type="search" class="campo" placeholder="Buscar por nome, código ou consultor" autocomplete="off" />
            <button v-if="store.filtros.busca" type="button" class="limpar-busca" aria-label="Limpar busca" @click="store.filtros.busca = ''">
              <X class="size-4" aria-hidden="true" />
            </button>
          </label>
          <label>
            <span class="sr-only">Nível</span>
            <select v-model="store.filtros.nivel" class="campo">
              <option value="">Todos os níveis</option>
              <option v-for="n in ['A', 'B', 'C']" :key="n" :value="n">Nível {{ n }}</option>
            </select>
          </label>
          <label>
            <span class="sr-only">Segmento</span>
            <select v-model="store.filtros.segmento" class="campo">
              <option value="">Todos os segmentos</option>
              <option v-for="s in store.segmentos" :key="s" :value="s">{{ s }}</option>
            </select>
          </label>
          <label>
            <span class="sr-only">Ordenar por</span>
            <select v-model="store.filtros.ordem" class="campo">
              <option value="faturamento">Maior faturamento</option>
              <option value="nome">Nome (A–Z)</option>
              <option value="sinais">Mais sinais</option>
            </select>
          </label>
        </div>

        <div class="placa mt-4" :aria-busy="store.carregandoLista">
          <table class="tabela">
            <thead>
              <tr>
                <th scope="col">Cliente</th>
                <th scope="col" class="col-larga">Código</th>
                <th scope="col" class="col-larga">Consultor</th>
                <th scope="col" class="col-larga">Segmento</th>
                <th scope="col" class="col-larga">Nível</th>
                <th scope="col" class="direita">Faturamento</th>
                <th scope="col" class="direita col-larga">Contratos ativos</th>
                <th scope="col" class="direita col-larga">Sinais</th>
              </tr>
            </thead>
            <tbody v-if="store.lista">
              <tr v-for="c in pagina" :key="c.id">
                <th scope="row" class="cliente">
                  <RouterLink :to="`/clientes/${c.id}`" class="nome">{{ c.nome }}</RouterLink>
                  <span class="sub">
                    {{ c.codigo }} · {{ c.consultor ?? 'sem consultor' }} · {{ c.segmento }} · nível {{ c.nivel ?? '—' }}
                    <span v-if="c.insights" :class="{ 'text-kairos-blush': c.sinaisCriticos }">
                      · {{ c.insights }} {{ c.insights === 1 ? 'sinal' : 'sinais' }}
                    </span>
                  </span>
                </th>
                <td class="col-larga mono text-kairos-muted">{{ c.codigo ?? '—' }}</td>
                <td class="col-larga text-kairos-muted">{{ c.consultor ?? '—' }}</td>
                <td class="col-larga text-kairos-muted">{{ c.segmento }}</td>
                <td class="col-larga mono">{{ c.nivel ?? '—' }}</td>
                <td class="direita" :class="{ mono: c.faturamento != null }">{{ faturamentoTexto(c) }}</td>
                <td class="mono direita col-larga">{{ c.contratosAtivos }}</td>
                <td class="mono direita col-larga" :class="c.sinaisCriticos ? 'text-kairos-blush' : c.insights ? 'text-kairos-white' : 'text-kairos-muted'">{{ c.insights }}</td>
              </tr>
              <tr v-if="!pagina.length">
                <td colspan="8" class="sem-linhas">
                  Nenhum cliente encontrado com esses filtros.
                  <button v-if="filtrando" type="button" class="link-acao ml-2" @click="limparFiltros">Limpar filtros</button>
                </td>
              </tr>
            </tbody>
            <tbody v-else aria-hidden="true">
              <tr v-for="n in 8" :key="n">
                <td colspan="8"><span class="esqueleto"></span></td>
              </tr>
            </tbody>
          </table>
        </div>

        <nav v-if="totalPaginas > 1" class="mt-3 flex items-center justify-end gap-3 text-sm text-kairos-muted" aria-label="Páginas da lista">
          <span class="mono">{{ store.pagina * POR_PAGINA + 1 }}–{{ Math.min((store.pagina + 1) * POR_PAGINA, total) }} de {{ total }}</span>
          <button type="button" class="botao-secundario !px-2" :disabled="store.pagina === 0" aria-label="Página anterior" @click="store.pagina--">
            <ChevronLeft class="size-4" aria-hidden="true" />
          </button>
          <button type="button" class="botao-secundario !px-2" :disabled="store.pagina >= totalPaginas - 1" aria-label="Próxima página" @click="store.pagina++">
            <ChevronRight class="size-4" aria-hidden="true" />
          </button>
        </nav>
      </template>
    </main>

    <ClienteNovoModal v-if="auth.podeEditar" :aberto="novoAberto" @fechar="novoAberto = false" />
  </div>
</template>

<style scoped>
.mono {
  font-family: var(--font-mono);
  font-size: 0.85rem;
}
.filtros {
  display: grid;
  grid-template-columns: minmax(14rem, 1fr) repeat(3, minmax(10rem, 13rem));
  gap: 0.5rem;
}
@media (max-width: 56.1875em) {
  .filtros {
    grid-template-columns: 1fr 1fr;
  }
  .filtros .busca {
    grid-column: 1 / -1;
  }
}
@media (max-width: 29.9375em) {
  .filtros {
    grid-template-columns: 1fr;
  }
}
.busca {
  position: relative;
  display: block;
}
.busca > svg {
  position: absolute;
  top: 50%;
  left: 0.75rem;
  transform: translateY(-50%);
  pointer-events: none;
}
.busca .campo {
  padding-inline: 2.2rem;
}
.limpar-busca {
  position: absolute;
  top: 50%;
  right: 0.35rem;
  display: grid;
  place-items: center;
  width: 2rem;
  height: 2rem;
  transform: translateY(-50%);
  border-radius: 0.25rem;
  color: var(--muted);
}
.limpar-busca:hover {
  color: var(--white);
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
.tabela tbody tr {
  transition: background-color 0.15s var(--ease-out);
}
.tabela tbody tr:hover {
  background: rgba(255, 255, 255, 0.025);
}
.cliente {
  font-weight: 500;
}
/* O link cobre a linha inteira: clicar em qualquer lugar abre o cliente. */
.tabela tbody tr {
  position: relative;
}
.nome::after {
  position: absolute;
  inset: 0;
  content: '';
}
.nome:focus-visible {
  outline: none;
}
.nome:focus-visible::after {
  outline: 2px solid var(--white);
  outline-offset: -2px;
}
.sub {
  display: none;
  margin-top: 0.15rem;
  font-size: 0.85rem;
  font-weight: 400;
  color: var(--muted);
}
.sem-linhas {
  padding: 2.5rem 1rem !important;
  text-align: center !important;
  color: var(--muted);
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
/* Até 1139px as 8 colunas não cabem (no tablet o Faturamento ficava fora da tela): código, consultor,
   segmento, nível e sinais passam para a linha de baixo do nome. */
@media (max-width: 71.1875em) {
  .tabela .col-larga {
    display: none;
  }
  .sub {
    display: block;
  }
  /* .tabela .cliente (e não só .cliente) para vencer o "white-space: nowrap" de ".tabela th". */
  .tabela .cliente {
    white-space: normal;
  }
}
@media (max-width: 37.4375em) {
  .tabela th,
  .tabela td {
    padding-inline: 1rem;
  }
}
@media (prefers-reduced-motion: reduce) {
  .esqueleto {
    animation: none;
  }
}
</style>
