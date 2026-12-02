<script setup>
import { computed, onMounted } from 'vue'
import { RotateCw, LoaderCircle, Shuffle } from 'lucide-vue-next'
import AppHeader from '../Components/AppHeader.vue'
import GraficoCenario from '../Components/GraficoCenario.vue'
import { useCenariosStore } from '../Stores/cenariosStore.js'
import { useSeriesStore } from '../Stores/seriesStore.js'
import { NIVEIS, trajetoria } from '../lib/cenarios.js'
import { nomeMes } from '../lib/series.js'

const store = useCenariosStore()
const seriesStore = useSeriesStore()
onMounted(() => {
  if (!store.carregado) store.carregar()
  seriesStore.carregar({ forcar: true })
})

const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', maximumFractionDigits: 0 })
// "+R$ 1.500" / "−R$ 1.500": sinal explícito, para a variação ler como variação.
const variacaoTexto = (valor) => `${valor > 0 ? '+' : valor < 0 ? '−' : ''}${moeda.format(Math.abs(valor))}`
const plural = (n, um, varios) => `${n} ${n === 1 ? um : varios}`

const b = computed(() => store.base)
const r = computed(() => store.resultado)
const variacaoPct = computed(() =>
  b.value?.ativos.valor ? Math.round((r.value.variacao / b.value.ativos.valor) * 100) : null
)

// ---------- Próximos 6 meses ----------
const moedaCurta = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', notation: 'compact', maximumFractionDigits: 1 })
const pct = (fracao) => `${Math.round(fracao * 100)}%`

// "2026-11" + 2 -> "2027-01"
function somarMeses(mes, n) {
  const [ano, m] = mes.split('-').map(Number)
  const total = ano * 12 + (m - 1) + n
  return `${Math.floor(total / 12)}-${String((total % 12) + 1).padStart(2, '0')}`
}

// Série de receita do recorte escolhido (carteira toda ou um segmento) e a previsão principal dela.
const serieBase = computed(() =>
  seriesStore.serie({ recorte: store.segmento ? 'segmento' : 'carteira', chave: store.segmento, metrica: 'receita_ativa' })
)
const historico = computed(() => serieBase.value?.historico.slice(-12) ?? [])
const principal = computed(() => serieBase.value?.metodos[0] ?? null)
const meses = computed(() => {
  if (principal.value) return principal.value.pontos.map((p) => p.mes)
  const ultimo = historico.value.at(-1)?.mes
  return ultimo ? Array.from({ length: 6 }, (_, i) => somarMeses(ultimo, i + 1)) : []
})
// Sem previsão (histórico curto): "sem mudanças" é a receita de hoje parada.
const semMudancas = computed(() =>
  principal.value ? principal.value.pontos.map((p) => p.valor) : meses.value.map(() => historico.value.at(-1)?.valor ?? 0)
)
const comCenario = computed(() => (r.value ? trajetoria(semMudancas.value, r.value.variacao) : semMudancas.value))

const mc = computed(() => store.simulacao.resultado)
// O leque só aparece se for destas premissas (desatualizado = some do gráfico, para não contradizer
// a linha do cenário) e dos mesmos meses do gráfico (trocar o recorte muda a série).
const leque = computed(() =>
  mc.value && !store.simulacaoDesatualizada && mc.value.meses.join() === meses.value.join()
    ? { p10: mc.value.p10, p50: mc.value.p50, p90: mc.value.p90 }
    : null
)

// Um controle por premissa. "sobre" diz a quantos itens de hoje a % se aplica, para o arredondamento ficar visível.
const controles = computed(() => {
  if (!b.value) return []
  return [
    { chave: 'cParaB', rotulo: 'Clientes C que viram B', max: 100, sobre: plural(b.value.porNivel.C, 'cliente C', 'clientes C') },
    { chave: 'bParaA', rotulo: 'Clientes B que viram A', max: 100, sobre: plural(b.value.porNivel.B, 'cliente B', 'clientes B') },
    { chave: 'pendentes', rotulo: 'Contratos pendentes que fecham', max: 100, sobre: plural(b.value.pendentes.quantidade, 'pendente', 'pendentes') },
    { chave: 'ativar', rotulo: 'Clientes sem contrato que fecham um', max: 100, sobre: plural(b.value.semContratoAtivo, 'cliente sem contrato ativo', 'clientes sem contrato ativo') },
    { chave: 'perda', rotulo: 'Contratos ativos perdidos', max: 50, sobre: plural(b.value.ativos.quantidade, 'contrato ativo', 'contratos ativos') },
  ]
})
</script>

<template>
  <div class="min-h-dvh bg-[var(--black)] text-kairos-white [font-variant-numeric:tabular-nums]">
    <AppHeader />

    <main class="kairos-container pt-8 pb-16 sm:pt-10">
      <div class="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 class="text-[clamp(1.75rem,3.2vw,2.5rem)] leading-[1.1] font-medium tracking-[-0.035em]">Cenários</h1>
          <p class="mt-2 max-w-[64ch] text-kairos-muted text-pretty">
            E se parte da carteira mudasse? Mexa nas premissas e veja o efeito na receita mensal em contratos ativos.
          </p>
        </div>
        <label v-if="store.carregado" class="w-full sm:w-56">
          <span class="rotulo">Recorte</span>
          <select v-model="store.segmento" class="campo">
            <option value="">Carteira toda</option>
            <option v-for="s in store.segmentos" :key="s" :value="s">{{ s }}</option>
          </select>
        </label>
      </div>

      <p class="aviso mt-5" role="note">
        <strong class="font-medium text-kairos-white">Simulação.</strong>
        Nada aqui é gravado. Os números partem da carteira de hoje e das premissas abaixo.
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
        v-else-if="b && !b.clientes"
        class="mt-8 rounded-[0.7rem] border border-[var(--line)] bg-[var(--black-soft)] p-[clamp(2rem,6vw,4rem)]"
      >
        <h2 class="text-xl font-medium">Sem clientes para simular</h2>
        <p class="mt-2 max-w-[52ch] text-kairos-muted">A simulação parte da carteira atual. Envie uma planilha primeiro.</p>
      </section>

      <div v-else class="grade mt-6" :aria-busy="!b">
        <!-- Premissas -->
        <section class="painel" aria-labelledby="t-premissas">
          <div class="flex items-center justify-between gap-3">
            <h2 id="t-premissas" class="font-medium">Premissas</h2>
            <div class="flex gap-3 text-sm">
              <button type="button" class="link-acao" @click="store.zerar()">Zerar</button>
              <button type="button" class="link-acao" @click="store.restaurar()">Padrão</button>
            </div>
          </div>

          <template v-if="b">
            <div v-for="ctl in controles" :key="ctl.chave" class="controle">
              <div class="flex items-baseline justify-between gap-3">
                <label :for="`p-${ctl.chave}`" class="text-sm">{{ ctl.rotulo }}</label>
                <output :for="`p-${ctl.chave}`" class="mono">{{ store.premissas[ctl.chave] }}%</output>
              </div>
              <input
                :id="`p-${ctl.chave}`"
                v-model.number="store.premissas[ctl.chave]"
                type="range"
                min="0"
                :max="ctl.max"
                step="5"
                class="faixa"
                :aria-describedby="`d-${ctl.chave}`"
              />
              <p :id="`d-${ctl.chave}`" class="text-[0.8rem] text-kairos-muted">
                {{ r.quantidades[ctl.chave] }} de {{ ctl.sobre }}
              </p>
            </div>
          </template>
          <div v-else aria-hidden="true" class="mt-4 grid gap-5"><span v-for="n in 5" :key="n" class="esqueleto h-12"></span></div>
        </section>

        <!-- Resultado -->
        <section class="resultado" aria-labelledby="t-resultado" aria-live="polite">
          <h2 id="t-resultado" class="sr-only">Resultado da simulação</h2>
          <template v-if="b">
            <div class="painel destaque">
              <p class="text-sm text-kairos-muted">Receita mensal em contratos ativos</p>
              <div class="mt-2 flex flex-wrap items-baseline gap-x-4 gap-y-1">
                <p class="mono text-kairos-muted line-through decoration-1">{{ moeda.format(b.ativos.valor) }}</p>
                <p class="mono text-[clamp(1.75rem,3.5vw,2.5rem)] leading-none text-kairos-white">{{ moeda.format(r.ativos.valor) }}</p>
              </div>
              <p class="mt-2 text-sm" :class="r.variacao < 0 ? 'text-kairos-blush' : 'text-kairos-muted'">
                <span class="mono">{{ variacaoTexto(r.variacao) }}</span>
                <template v-if="variacaoPct !== null"> ({{ variacaoPct > 0 ? '+' : '' }}{{ variacaoPct }}%)</template>
                · contratos ativos <span class="mono">{{ b.ativos.quantidade }} → {{ r.ativos.quantidade }}</span>
              </p>
            </div>

            <div v-if="historico.length" class="painel">
              <div class="flex flex-wrap items-baseline justify-between gap-2">
                <h3 class="text-sm font-medium">Próximos 6 meses</h3>
                <p v-if="principal" class="text-[0.8rem] text-kairos-muted">base: previsão por {{ principal.nome }}</p>
              </div>
              <GraficoCenario
                class="mt-3"
                titulo="Receita mensal nos próximos 6 meses: sem mudanças, com o cenário e o leque das simulações"
                :historico="historico"
                :meses="meses"
                :sem-mudancas="semMudancas"
                :com-cenario="comCenario"
                :leque="leque"
                :meta="store.meta || null"
                :formatar-valor="(v) => moeda.format(v)"
                :formatar-eixo="(v) => moedaCurta.format(v)"
              />

              <!-- Monte Carlo -->
              <div class="monte-carlo mt-4">
                <label class="w-full sm:w-52">
                  <span class="rotulo">Meta de receita mensal (opcional)</span>
                  <input v-model.number="store.meta" type="number" min="0" step="1000" class="campo" placeholder="ex.: 100000" />
                </label>
                <button type="button" class="botao-secundario" :disabled="store.simulacao.estado === 'rodando'" @click="store.simularIncerteza()">
                  <LoaderCircle v-if="store.simulacao.estado === 'rodando'" class="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
                  <Shuffle v-else class="size-4" aria-hidden="true" />
                  {{ store.simulacao.estado === 'rodando' ? 'Simulando…' : 'Simular incerteza' }}
                </button>
              </div>
              <p class="mt-2 text-[0.8rem] text-kairos-muted text-pretty">
                Simular incerteza sorteia 2.000 futuros: cada evento acontece ou não com a chance escolhida, num mês sorteado,
                e a previsão base pode errar para cima ou para baixo como errou no passado.
              </p>

              <p v-if="store.simulacao.estado === 'erro'" role="alert" class="mt-3 text-sm text-kairos-blush">{{ store.simulacao.mensagem }}</p>
              <div v-else-if="mc" class="mt-3 grid gap-1 text-sm" :class="{ 'opacity-50': store.simulacaoDesatualizada }">
                <p v-if="store.simulacaoDesatualizada" class="text-kairos-blush">
                  As premissas mudaram depois desta simulação. Clique em Simular incerteza de novo.
                </p>
                <p class="text-kairos-muted">
                  Em 80% das {{ mc.simulacoes.toLocaleString('pt-BR') }} simulações, a receita em {{ nomeMes(mc.meses.at(-1)) }} fica entre
                  <span class="mono text-kairos-white">{{ moeda.format(mc.p10.at(-1)) }}</span> e
                  <span class="mono text-kairos-white">{{ moeda.format(mc.p90.at(-1)) }}</span>
                  (mediana <span class="mono text-kairos-white">{{ moeda.format(mc.p50.at(-1)) }}</span>).
                </p>
                <p class="text-kairos-muted">
                  Chance de terminar acima da receita de hoje: <span class="mono text-kairos-white">{{ pct(mc.chanceAcimaDeHoje) }}</span>.
                  <template v-if="mc.chanceMeta != null">
                    Chance de atingir a meta de {{ moeda.format(mc.meta) }} em {{ nomeMes(mc.meses.at(-1)) }}:
                    <span class="mono" :class="mc.chanceMeta < 0.5 ? 'text-kairos-blush' : 'text-kairos-white'">{{ pct(mc.chanceMeta) }}</span>.
                  </template>
                </p>
              </div>
            </div>

            <div class="painel">
              <h3 class="text-sm font-medium">De onde vem a diferença</h3>
              <dl class="efeitos mt-3">
                <div v-for="e in r.efeitos" :key="e.chave">
                  <dt>{{ e.rotulo }} <span class="mono text-kairos-muted">{{ e.quantidade }}</span></dt>
                  <dd class="mono" :class="e.valor < 0 ? 'text-kairos-blush' : e.valor > 0 ? 'text-kairos-white' : 'text-kairos-muted'">
                    {{ variacaoTexto(e.valor) }}
                  </dd>
                </div>
              </dl>
            </div>

            <div class="painel">
              <h3 class="text-sm font-medium">Clientes por nível</h3>
              <div v-for="linha in [{ nome: 'Hoje', dados: b.porNivel }, { nome: 'Cenário', dados: r.porNivel }]" :key="linha.nome" class="nivel-linha mt-3">
                <span class="text-sm text-kairos-muted">{{ linha.nome }}</span>
                <div
                  class="barra"
                  role="img"
                  :aria-label="`${linha.nome}: ` + NIVEIS.map((n) => `nível ${n} ${linha.dados[n]}`).join(', ')"
                >
                  <span v-for="n in NIVEIS" :key="n" :class="`nivel-${n}`" :style="{ flexGrow: linha.dados[n] }"></span>
                </div>
                <span class="mono text-[0.85rem] text-kairos-muted">{{ NIVEIS.map((n) => `${n} ${linha.dados[n]}`).join(' · ') }}</span>
              </div>
            </div>

            <details class="painel premissas-base">
              <summary class="cursor-pointer text-sm font-medium">Como a conta é feita</summary>
              <ul class="mt-3 grid gap-2 text-sm text-kairos-muted">
                <li>
                  Valor médio em contratos ativos por cliente, hoje:
                  <span class="mono text-kairos-white">{{ NIVEIS.map((n) => `${n} ${moeda.format(b.valorMedioNivel[n])}`).join(' · ') }}</span>.
                  Quem sobe de nível passa a valer a média do nível novo.
                </li>
                <li>
                  Pendente que fecha entra com o valor médio dos pendentes
                  (<span class="mono text-kairos-white">{{ moeda.format(b.pendentes.quantidade ? b.pendentes.valor / b.pendentes.quantidade : 0) }}</span>).
                </li>
                <li>
                  Novo contrato e contrato perdido valem o ticket médio de hoje
                  (<span class="mono text-kairos-white">{{ moeda.format(b.ticketMedio) }}</span>).
                </li>
                <li>As porcentagens viram quantidades inteiras: não existe meio cliente nem meio contrato.</li>
              </ul>
            </details>
          </template>
          <div v-else aria-hidden="true" class="grid gap-4"><span class="esqueleto h-32"></span><span class="esqueleto h-48"></span></div>
        </section>
      </div>
    </main>
  </div>
</template>

<style scoped>
.mono {
  font-family: var(--font-mono);
}
.aviso {
  padding: 0.75rem 1rem;
  border: 1px solid rgba(254, 200, 200, 0.35);
  border-radius: 0.25rem;
  background: rgba(254, 200, 200, 0.04);
  font-size: 0.875rem;
  color: var(--muted);
}
.grade {
  display: grid;
  grid-template-columns: minmax(0, 22rem) minmax(0, 1fr);
  align-items: start;
  gap: 1rem;
}
@media (max-width: 56.1875em) {
  .grade {
    grid-template-columns: minmax(0, 1fr); /* 1fr não encolhe abaixo do conteúdo: em 320px os cartões passavam da tela */
  }
}
.resultado {
  display: grid;
  grid-template-columns: minmax(0, 1fr); /* sem isto a coluna implícita não encolhe abaixo do conteúdo (320px) */
  gap: 1rem;
}
.painel {
  padding: 1.25rem;
  border: 1px solid var(--line);
  border-radius: 0.7rem;
  background: var(--black-soft);
}
.destaque {
  padding-block: 1.5rem;
}
.monte-carlo {
  display: flex;
  flex-wrap: wrap;
  align-items: end;
  gap: 0.75rem;
}
.controle {
  display: grid;
  gap: 0.35rem;
  margin-top: 1.25rem;
}
.controle output {
  font-size: 0.875rem;
}

/* Controle deslizante: trilho fino claro e marcador branco, no tom monocromático do resto do app. */
.faixa {
  width: 100%;
  height: 1.5rem;
  background: transparent;
  accent-color: var(--white);
  cursor: pointer;
}
.faixa:focus-visible {
  outline: 2px solid var(--white);
  outline-offset: 2px;
  border-radius: 0.25rem;
}

.efeitos {
  display: grid;
}
.efeitos > div {
  display: flex;
  justify-content: space-between;
  gap: 1rem;
  padding-block: 0.6rem;
  border-top: 1px solid var(--line);
  font-size: 0.875rem;
}
.efeitos > div:first-child {
  border-top: 0;
  padding-top: 0;
}

.nivel-linha {
  display: grid;
  grid-template-columns: 4.5rem minmax(0, 1fr) auto;
  align-items: center;
  gap: 0.75rem;
}
@media (max-width: 29.9375em) {
  .nivel-linha {
    grid-template-columns: 4rem minmax(0, 1fr);
  }
  .nivel-linha > span:last-child {
    grid-column: 2;
  }
}
.barra {
  display: flex;
  gap: 2px;
  height: 0.75rem;
  overflow: hidden;
  border-radius: 0.25rem;
}
.barra > span {
  flex-basis: 0;
  min-width: 2px;
  transition: flex-grow 0.3s var(--ease-out);
}
/* Mesmas cores de nível do Painel: A mais claro, C mais escuro. */
.nivel-A { background: var(--white); }
.nivel-B { background: rgba(244, 242, 237, 0.55); }
.nivel-C { background: rgba(244, 242, 237, 0.22); }

.premissas-base summary::marker {
  color: var(--muted);
}

.esqueleto {
  display: block;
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
  .barra > span {
    transition: none;
  }
}
</style>
