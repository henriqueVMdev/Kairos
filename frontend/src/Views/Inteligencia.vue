<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { Search, RotateCw, LoaderCircle, X } from 'lucide-vue-next'
import AppHeader from '../Components/AppHeader.vue'
import GraficoLinha from '../Components/GraficoLinha.vue'
import GraficoDispersao from '../Components/GraficoDispersao.vue'
import { useInteligenciaStore } from '../Stores/inteligenciaStore.js'
import { useSeriesStore } from '../Stores/seriesStore.js'
import { useClientesStore } from '../Stores/clientesStore.js'
import { useAuthStore } from '../Stores/authStore.js'
import { nomeMes, ultimoMesExemplo } from '../lib/series.js'

const store = useInteligenciaStore()
const seriesStore = useSeriesStore()
const clientes = useClientesStore()
const auth = useAuthStore()
const router = useRouter()
onMounted(() => {
  store.carregar()
  seriesStore.carregar({ forcar: true })
  clientes.carregarLista() // receita e faturamento de cada cliente, para a dispersão
})

// Recalcular muda sinais, previsões e receita: recarrega tudo.
async function recalcular() {
  await store.recalcular()
  seriesStore.carregar({ forcar: true })
  clientes.carregarLista()
}

const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', maximumFractionDigits: 0 })
const moedaCurta = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', notation: 'compact', maximumFractionDigits: 1 })
const numero = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 })
const estatisticasCarteira = computed(() => store.estatisticas.filter((e) => e.recorte === 'carteira'))
// A mesma estatística com medidas nas linhas, para a tabela do celular.
const estatisticasVirada = computed(() => {
  const es = estatisticasCarteira.value
  const cv = (e) => (e.coeficienteVariacao == null ? '—' : numero.format(e.coeficienteVariacao) + '%')
  return [
    { nome: 'Média', valores: es.map((e) => moedaCurta.format(e.media)) },
    { nome: 'Mediana', valores: es.map((e) => moedaCurta.format(e.mediana)) },
    { nome: 'Desvio padrão', valores: es.map((e) => moedaCurta.format(e.desvioPadrao)) },
    { nome: 'Amplitude', valores: es.map((e) => moedaCurta.format(e.amplitude)) },
    { nome: 'CV', valores: es.map(cv) },
    { nome: 'Q1', valores: es.map((e) => moedaCurta.format(e.q1)) },
    { nome: 'Q3', valores: es.map((e) => moedaCurta.format(e.q3)) },
  ]
})

// ---------- Previsões ----------
const ABAS = [
  { id: 'receita', rotulo: 'Receita', filtro: { recorte: 'carteira', metrica: 'receita_ativa' }, dinheiro: true,
    titulo: 'Receita mensal em contratos ativos' },
  { id: 'novos', rotulo: 'Novos contratos', filtro: { recorte: 'carteira', metrica: 'novos_contratos' },
    titulo: 'Novos contratos por mês' },
  { id: 'segmentos', rotulo: 'Receita por segmento', dinheiro: true, titulo: 'Receita mensal por segmento' },
  { id: 'clientes', rotulo: 'Clientes ativos', filtro: { recorte: 'carteira', metrica: 'clientes_ativos' },
    titulo: 'Clientes com contrato ativo' },
]
const aba = ref('receita')
const comparar = ref(false)
const abaAtual = computed(() => ABAS.find((a) => a.id === aba.value))

const linhas = computed(() => {
  if (!seriesStore.carregado) return []
  if (aba.value === 'segmentos') {
    return seriesStore.segmentos
      .map((chave) => ({ nome: chave, ...seriesStore.serie({ recorte: 'segmento', chave, metrica: 'receita_ativa' }) }))
      .filter((l) => l.historico?.length && l.historico.some((p) => p.valor > 0))
  }
  const s = seriesStore.serie(abaAtual.value.filtro)
  return s?.historico.length ? [{ nome: abaAtual.value.titulo, ...s }] : []
})
const metodosDaAba = computed(() => (linhas.value.length === 1 ? linhas.value[0].metodos : []))
// Mesmo limite dos sinais de previsão (data-python/insights.py, PREVISAO_ERRO_MAXIMO).
const ERRO_ALTO = 20
const erroAlto = computed(() => (metodosDaAba.value[0]?.erro ?? 0) > ERRO_ALTO)
const exemploAte = computed(() => (linhas.value[0] ? ultimoMesExemplo(linhas.value[0].historico) : null))
const formatarValor = computed(() => (abaAtual.value.dinheiro ? (v) => moeda.format(v) : (v) => numero.format(v)))
const formatarEixo = computed(() => (abaAtual.value.dinheiro ? (v) => moedaCurta.format(v) : (v) => numero.format(v)))

// ---------- Potencial × receita ----------
const pontos = computed(() =>
  (clientes.lista ?? [])
    .filter((c) => c.faturamentoReferencia > 0 && c.nivel)
    .map((c) => ({ id: c.id, nome: c.nome, x: c.faturamentoReferencia, y: c.receitaMensal, nivel: c.nivel }))
)
// "Fatura muito" = acima da mediana de faturamento; "contrata pouco" = abaixo da receita média.
const corteX = computed(() => {
  const xs = pontos.value.map((p) => p.x).sort((a, b) => a - b)
  return xs.length ? xs[Math.floor(xs.length / 2)] : null
})
const corteY = computed(() => {
  const media = pontos.value.reduce((s, p) => s + p.y, 0) / (pontos.value.length || 1)
  return media > 0 ? media : null
})
const oportunidades = computed(() =>
  corteX.value == null || corteY.value == null
    ? []
    : pontos.value.filter((p) => p.x >= corteX.value && p.y < corteY.value).sort((a, b) => b.x - a.x).slice(0, 5)
)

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
          @click="recalcular"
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

      <!-- Previsões -->
      <section v-if="seriesStore.carregado" id="previsoes" class="painel-grafico mt-8" aria-labelledby="t-previsoes">
        <div class="flex flex-wrap items-center justify-between gap-3">
          <h2 id="t-previsoes" class="text-lg font-medium">Previsões para 6 meses</h2>
          <div class="flex flex-wrap items-center gap-4">
            <div class="alternador" role="radiogroup" aria-label="Série da previsão">
              <button v-for="a in ABAS" :key="a.id" type="button" role="radio" :aria-checked="aba === a.id" @click="aba = a.id">
                {{ a.rotulo }}
              </button>
            </div>
            <label v-if="aba !== 'segmentos'" class="flex min-h-10 items-center gap-2 text-sm text-kairos-muted">
              <input v-model="comparar" type="checkbox" class="size-[1.1rem] accent-[var(--white)]" />
              Comparar com os outros métodos
            </label>
          </div>
        </div>

        <template v-if="linhas.length">
          <GraficoLinha
            class="mt-5"
            :titulo="`${abaAtual.titulo}: histórico e previsão de 6 meses`"
            :linhas="linhas"
            :comparar="comparar && aba !== 'segmentos'"
            :formatar-valor="formatarValor"
            :formatar-eixo="formatarEixo"
            :altura="300"
          />
          <div class="mt-4 grid gap-2 text-sm text-kairos-muted text-pretty">
            <p v-if="metodosDaAba.length">
              <strong class="font-medium text-kairos-white">Como o método foi escolhido:</strong>
              o sistema esconde os últimos 3 meses, prevê esses meses com cada método e compara com o que aconteceu.
              Erro médio no teste:
              <template v-for="(m, i) in metodosDaAba" :key="m.metodo">
                <span :class="{ 'text-kairos-white': m.principal }">{{ m.nome }} {{ m.erro != null ? `${m.erro.toLocaleString('pt-BR')}%` : '(sem teste)' }}</span><template v-if="m.principal"> (escolhido)</template><template v-if="i < metodosDaAba.length - 1"> · </template>
              </template>.
            </p>
            <p v-else-if="aba !== 'segmentos'">
              A previsão aparece com pelo menos 6 meses de histórico (hoje: {{ linhas[0].historico.length }}).
            </p>
            <p v-else>Cada segmento tem a sua previsão, pelo método que menos errou nele. A área de incerteza aparece nas séries únicas.</p>
            <p v-if="erroAlto" class="text-kairos-blush">
              Mesmo o melhor método errou mais de {{ ERRO_ALTO }}% no teste: esta série varia muito de um mês para o outro.
              Leia a previsão como tendência geral, não como número exato.
            </p>
            <p>
              A área sombreada é onde o valor fica em 80% dos casos; ela alarga quanto mais distante o mês.
              <template v-if="exemploAte">Até {{ nomeMes(exemploAte) }}, o histórico é de demonstração.</template>
            </p>
          </div>
        </template>
        <p v-else class="mt-4 text-sm text-kairos-muted">Ainda não há histórico para esta série.</p>
      </section>

      <!-- Potencial × receita -->
      <section v-if="pontos.length" class="painel-grafico mt-4" aria-labelledby="t-potencial">
        <h2 id="t-potencial" class="text-lg font-medium">Potencial × receita</h2>
        <p class="mt-1 max-w-[70ch] text-sm text-kairos-muted text-pretty">
          Cada ponto é um cliente: quanto mais à direita, maior o negócio dele; quanto mais alto, mais ele paga por mês.
          Clique num ponto para abrir a ficha.
        </p>
        <div class="potencial mt-5">
          <GraficoDispersao
            titulo="Dispersão de clientes: faturamento do cliente contra a receita mensal que ele gera"
            :pontos="pontos"
            :corte-x="corteX"
            :corte-y="corteY"
            :formatar-x="(v) => moedaCurta.format(v)"
            :formatar-y="(v) => moedaCurta.format(v)"
            :altura="340"
            @abrir="(id) => router.push(`/clientes/${id}`)"
          />
          <div>
            <h3 class="text-sm font-medium">Grandes que contratam pouco</h3>
            <p class="mt-1 text-[0.8rem] text-kairos-muted">Faturamento acima da mediana da carteira e receita abaixo da média.</p>
            <ol v-if="oportunidades.length" class="mt-3 grid gap-2">
              <li v-for="o in oportunidades" :key="o.id" class="oportunidade">
                <RouterLink :to="`/clientes/${o.id}`" class="cliente-link font-medium">{{ o.nome }}</RouterLink>
                <span class="mono block text-[0.8rem] text-kairos-muted">
                  nível {{ o.nivel }} · fatura {{ moedaCurta.format(o.x) }} · paga {{ moedaCurta.format(o.y) }}/mês
                </span>
              </li>
            </ol>
            <p v-else class="mt-3 text-sm text-kairos-muted">Nenhum cliente nessa situação agora.</p>
          </div>
        </div>
        <p class="mt-3 text-[0.8rem] text-kairos-muted">
          Clientes da mesma faixa de faturamento aparecem levemente espalhados, para não ficarem um em cima do outro.
        </p>
      </section>

      <!-- Estatística descritiva da carteira (data-python/analise.py) -->
      <section v-if="estatisticasCarteira.length" class="painel-grafico mt-4" aria-labelledby="t-estatisticas">
        <h2 id="t-estatisticas" class="text-lg font-medium">Estatística da carteira</h2>
        <p class="mt-1 max-w-[70ch] text-sm text-kairos-muted text-pretty">
          CV (coeficiente de variação) acima de 30% indica carteira desigual: a média sozinha engana, olhe a mediana.
        </p>
        <div class="mt-4 overflow-x-auto max-[56.1875em]:hidden">
          <table class="w-full text-sm">
            <thead class="text-left text-kairos-muted">
              <tr><th class="py-2 pr-4 font-normal">Medida</th><th class="pr-4 font-normal">Média</th><th class="pr-4 font-normal">Mediana</th>
                <th class="pr-4 font-normal">Desvio padrão</th><th class="pr-4 font-normal">Amplitude</th><th class="pr-4 font-normal">CV</th>
                <th class="font-normal">Q1 · Q3</th></tr>
            </thead>
            <tbody class="mono">
              <tr v-for="e in estatisticasCarteira" :key="e.medida" class="border-t border-[var(--line)]">
                <td class="py-2 pr-4 font-sans">{{ e.medida === 'receita_mensal' ? 'Receita mensal por cliente' : 'Faturamento anual' }}</td>
                <td class="pr-4">{{ moedaCurta.format(e.media) }}</td><td class="pr-4">{{ moedaCurta.format(e.mediana) }}</td>
                <td class="pr-4">{{ moedaCurta.format(e.desvioPadrao) }}</td><td class="pr-4">{{ moedaCurta.format(e.amplitude) }}</td>
                <td class="pr-4">{{ e.coeficienteVariacao == null ? '—' : numero.format(e.coeficienteVariacao) + '%' }}</td>
                <td>{{ moedaCurta.format(e.q1) }} · {{ moedaCurta.format(e.q3) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <!-- No celular e no tablet as 7 colunas não cabem: a mesma tabela, virada (medidas nas linhas). -->
        <table class="mt-4 hidden w-full text-sm max-[56.1875em]:table">
          <thead class="text-left text-kairos-muted">
            <tr>
              <th class="py-2 pr-3 font-normal"><span class="sr-only">Medida</span></th>
              <th v-for="e in estatisticasCarteira" :key="e.medida" class="py-2 pr-3 text-right font-normal last:pr-0">
                {{ e.medida === 'receita_mensal' ? 'Receita mensal por cliente' : 'Faturamento anual' }}
              </th>
            </tr>
          </thead>
          <tbody class="mono">
            <tr v-for="linha in estatisticasVirada" :key="linha.nome" class="border-t border-[var(--line)]">
              <th scope="row" class="py-2 pr-3 text-left font-sans font-normal text-kairos-muted">{{ linha.nome }}</th>
              <td v-for="(v, k) in linha.valores" :key="k" class="py-2 pr-3 text-right last:pr-0">{{ v }}</td>
            </tr>
          </tbody>
        </table>
      </section>

      <h2 class="mt-10 text-lg font-medium">Sinais</h2>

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
        <div class="tipos mt-4" role="group" aria-label="Filtrar por tipo de sinal">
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
            <span class="mt-2 block font-mono text-[clamp(1.5rem,2.6vw,1.9rem)] leading-none">{{ store.lista ? store.porTipo[tipo] : '–' }}</span>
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
.mono {
  font-family: var(--font-mono);
}
.painel-grafico {
  padding: 1.25rem 1.25rem 1rem;
  border: 1px solid var(--line);
  border-radius: 0.7rem;
  background: var(--black-soft);
}
/* Abas da previsão: botões que funcionam como rádio (mesmo visual do Painel). */
.alternador {
  display: inline-flex;
  flex-wrap: wrap;
  padding: 2px;
  border: 1px solid var(--line);
  border-radius: 999px;
}
.alternador button {
  min-height: 2rem;
  padding-inline: 0.75rem;
  border-radius: 999px;
  font-size: 0.85rem;
  color: var(--muted);
  transition: background-color 0.2s var(--ease-out), color 0.2s var(--ease-out);
}
.alternador button:hover {
  color: var(--white);
}
.alternador button[aria-checked='true'] {
  background: var(--white);
  color: var(--black);
}
.alternador button:focus-visible {
  outline: 2px solid var(--white);
  outline-offset: 2px;
}
.potencial {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 16rem;
  gap: 1.5rem;
  align-items: start;
}
@media (max-width: 56.1875em) {
  .potencial {
    /* minmax(0, ...) e não 1fr: 1fr não encolhe abaixo do conteúdo, e em 320px o gráfico passava da tela */
    grid-template-columns: minmax(0, 1fr);
  }
}
.oportunidade {
  padding-bottom: 0.5rem;
  border-bottom: 1px solid var(--line);
}
.tipos {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.75rem;
}
@media (max-width: 43.6875em) {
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
@media (max-width: 37.4375em) {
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
