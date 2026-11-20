<script setup>
import { onMounted } from 'vue'
import { RouterLink } from 'vue-router'
import { Search, RotateCw, LoaderCircle, X } from 'lucide-vue-next'
import AppHeader from '../Components/AppHeader.vue'
import { useInteligenciaStore } from '../Stores/inteligenciaStore.js'
import { useAuthStore } from '../Stores/authStore.js'

const store = useInteligenciaStore()
const auth = useAuthStore()
onMounted(() => store.carregar())

const TIPOS = {
  anomalia: { rotulo: 'Anomalia', descricao: 'faturamento fora do padrão do segmento', forte: true },
  risco: { rotulo: 'Risco', descricao: 'contrato parado ou cliente importante sem contrato', forte: true },
  oportunidade: { rotulo: 'Oportunidade', descricao: 'espaço para subir de nível ou vender mais', forte: false },
}

const dataCurta = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric' })
// dataGeracao vem como "2026-11-19" (LocalDate). T00:00 evita o fuso deslocar para o dia anterior.
const formatarData = (iso) => (iso ? dataCurta.format(new Date(`${iso}T00:00`)) : '')

function alternarTipo(tipo) {
  store.filtros.tipo = store.filtros.tipo === tipo ? '' : tipo
}
</script>

<template>
  <div class="min-h-dvh bg-[var(--black)] text-kairos-white [font-variant-numeric:tabular-nums]">
    <AppHeader />

    <main class="kairos-container pt-8 pb-16 sm:pt-10">
      <div class="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 class="text-[clamp(1.75rem,3.2vw,2.5rem)] leading-[1.1] font-medium tracking-[-0.035em]">
            Inteligência
            <span v-if="store.lista" class="ml-2 font-mono text-[1.3rem] font-normal text-kairos-muted">{{ store.lista.length }}</span>
          </h1>
          <p class="mt-2 max-w-[62ch] text-kairos-muted text-pretty">
            Sinais que a análise encontrou nos clientes e contratos. Anomalias e riscos aparecem primeiro.
          </p>
        </div>
        <button
          v-if="auth.podeEditar"
          type="button"
          class="botao-secundario"
          :disabled="store.recalculo.estado === 'rodando'"
          @click="store.recalcular()"
        >
          <LoaderCircle v-if="store.recalculo.estado === 'rodando'" class="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
          <RotateCw v-else class="size-4" aria-hidden="true" />
          {{ store.recalculo.estado === 'rodando' ? 'Analisando…' : 'Recalcular sinais' }}
        </button>
      </div>

      <p
        v-if="store.recalculo.mensagem"
        role="status"
        class="mt-4 text-sm"
        :class="store.recalculo.estado === 'erro' ? 'text-kairos-blush' : 'text-kairos-muted'"
      >
        {{ store.recalculo.mensagem }}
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
        <h2 class="text-xl font-medium">Nenhum sinal ainda</h2>
        <p class="mt-2 max-w-[56ch] text-kairos-muted">
          Os sinais aparecem depois que a análise roda sobre os clientes e contratos da carteira.
          <template v-if="auth.podeEditar">Use "Recalcular sinais" depois de enviar uma planilha.</template>
        </p>
      </section>

      <template v-else>
        <!-- Resumo por tipo: cada bloco também filtra a lista -->
        <div class="tipos mt-8" role="group" aria-label="Filtrar por tipo de sinal">
          <button
            v-for="(t, tipo) in TIPOS"
            :key="tipo"
            type="button"
            class="tipo"
            :class="{ ativo: store.filtros.tipo === tipo, forte: t.forte }"
            :aria-pressed="store.filtros.tipo === tipo"
            @click="alternarTipo(tipo)"
          >
            <span class="flex items-center gap-2 text-sm">
              <span class="ponto" aria-hidden="true"></span>{{ t.rotulo }}
            </span>
            <span class="mt-2 block font-mono text-[1.75rem] leading-none">{{ store.lista ? store.porTipo[tipo] : '–' }}</span>
            <span class="mt-2 block text-[0.85rem] text-kairos-muted text-pretty">{{ t.descricao }}</span>
          </button>
        </div>

        <div class="mt-6 flex flex-wrap items-center gap-3" role="search">
          <label class="busca">
            <span class="sr-only">Buscar por cliente ou descrição</span>
            <Search class="size-4 text-kairos-muted" aria-hidden="true" />
            <input v-model="store.filtros.busca" type="search" class="campo" placeholder="Buscar por cliente ou descrição" autocomplete="off" />
            <button v-if="store.filtros.busca" type="button" class="limpar-busca" aria-label="Limpar busca" @click="store.filtros.busca = ''">
              <X class="size-4" aria-hidden="true" />
            </button>
          </label>
          <p v-if="store.lista && (store.filtros.tipo || store.filtros.busca)" class="text-sm text-kairos-muted">
            {{ store.filtrados.length }} de {{ store.lista.length }}
            <button type="button" class="link-acao ml-2" @click="store.filtros = { tipo: '', busca: '' }">Limpar filtros</button>
          </p>
        </div>

        <div class="placa mt-4" :aria-busy="store.carregando && !store.lista">
          <ol v-if="store.lista" class="sinais">
            <li v-for="i in store.filtrados" :key="i.id" class="sinal">
              <p class="sinal-tipo" :class="{ forte: TIPOS[i.tipo]?.forte }">
                <span class="ponto" aria-hidden="true"></span>{{ TIPOS[i.tipo]?.rotulo ?? i.tipo }}
              </p>
              <div class="min-w-0">
                <RouterLink v-if="i.clienteId" :to="`/clientes/${i.clienteId}`" class="cliente-link font-medium">{{ i.clienteNome }}</RouterLink>
                <p v-else class="font-medium">Carteira</p>
                <p class="mt-1 text-sm text-kairos-muted text-pretty">{{ i.descricao }}</p>
              </div>
              <p class="font-mono text-[0.85rem] text-kairos-muted">{{ formatarData(i.dataGeracao) }}</p>
            </li>
            <li v-if="!store.filtrados.length" class="py-10 text-center text-kairos-muted">Nenhum sinal com esses filtros.</li>
          </ol>
          <div v-else aria-hidden="true" class="grid gap-3 p-5">
            <span v-for="n in 6" :key="n" class="esqueleto"></span>
          </div>
        </div>
      </template>
    </main>
  </div>
</template>

<style scoped>
.tipos {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.75rem;
}
@media (max-width: 699px) {
  .tipos {
    grid-template-columns: 1fr;
  }
}
.tipo {
  padding: 1rem 1.25rem;
  border: 1px solid var(--line);
  border-radius: 0.7rem;
  background: var(--black-soft);
  text-align: left;
  color: var(--muted);
  transition: border-color 0.15s var(--ease-out), background-color 0.15s var(--ease-out);
}
.tipo:hover {
  border-color: rgba(255, 255, 255, 0.28);
}
.tipo > span:nth-child(2) {
  color: var(--white);
}
.tipo.ativo {
  border-color: var(--white);
  background: rgba(255, 255, 255, 0.04);
}
.tipo.forte.ativo {
  border-color: var(--blush);
}
.tipo:focus-visible {
  outline: 2px solid var(--white);
  outline-offset: 2px;
}
.ponto {
  display: inline-block;
  width: 0.45rem;
  height: 0.45rem;
  border-radius: 50%;
  background: var(--muted);
}
.forte .ponto {
  background: var(--blush);
}

.busca {
  position: relative;
  display: block;
  width: min(100%, 26rem);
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
  border: 1px solid var(--line);
  border-radius: 0.7rem;
  background: var(--black-soft);
}
.sinais {
  display: grid;
  padding-inline: 1.25rem;
}
.sinal {
  display: grid;
  grid-template-columns: 8rem minmax(0, 1fr) auto;
  gap: 0.25rem 1rem;
  padding-block: 1rem;
  border-top: 1px solid var(--line);
}
.sinal:first-child {
  border-top: 0;
}
.sinal-tipo {
  display: inline-flex;
  align-items: center;
  gap: 0.45rem;
  height: 1.5rem;
  font-size: 0.85rem;
  color: var(--muted);
}
.sinal-tipo.forte {
  color: var(--blush);
}
.cliente-link:hover {
  text-decoration: underline;
  text-underline-offset: 3px;
}
@media (max-width: 599px) {
  .sinais {
    padding-inline: 1rem;
  }
  .sinal {
    grid-template-columns: minmax(0, 1fr) auto;
  }
  .sinal > div {
    grid-column: 1 / -1;
    grid-row: 2;
  }
}
.esqueleto {
  display: block;
  height: 3.25rem;
  border-radius: 0.25rem;
  background: rgba(255, 255, 255, 0.05);
  animation: pulsar 1.4s var(--ease-smooth) infinite alternate;
}
@keyframes pulsar {
  to {
    background: rgba(255, 255, 255, 0.09);
  }
}
@media (prefers-reduced-motion: reduce) {
  .esqueleto {
    animation: none;
  }
}
</style>
