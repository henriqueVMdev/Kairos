<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { Upload as UploadIcon, RotateCw } from 'lucide-vue-next'
import AppHeader from '../Components/AppHeader.vue'
import GraficoXY from '../Components/GraficoXY.vue'
import GraficoLinha from '../Components/GraficoLinha.vue'
import { usePainelStore } from '../Stores/painelStore.js'
import { useAuthStore } from '../Stores/authStore.js'
import { useSeriesStore } from '../Stores/seriesStore.js'
import { nomeMes, ultimoMesExemplo } from '../lib/series.js'

// envioId vem da rota /painel/planilha/:envioId: o painel só com os clientes daquela planilha. Sem ele, a carteira inteira.
const props = defineProps({ envioId: { type: [String, Number], default: null } })
const router = useRouter()
const store = usePainelStore()
const seriesStore = useSeriesStore()
const envioAtual = computed(() => (props.envioId ? Number(props.envioId) : null))
function carregarTudo() {
  store.carregar(envioAtual.value)
  // O histórico e a previsão são da carteira inteira: não existem por planilha.
  if (!envioAtual.value) seriesStore.carregar({ forcar: true }) // a carteira pode ter mudado desde a última visita
}
onMounted(carregarTudo)
watch(envioAtual, carregarTudo)

// Seletor do recorte: "Carteira inteira" ou uma planilha enviada.
const recorte = computed({
  get: () => (envioAtual.value ? String(envioAtual.value) : ''),
  set: (v) => router.push(v ? `/painel/planilha/${v}` : '/painel'),
})
const envioSelecionado = computed(() => store.envios.find((e) => e.id === envioAtual.value) ?? null)
const rotuloEnvio = (e) =>
  `${e.nomeArquivo} · ${formatarDataHora(e.data)}${e.clientes != null ? ` · ${e.clientes} ${e.clientes === 1 ? 'cliente' : 'clientes'}` : ''}`

// ---------- Receita mensal: histórico e previsão ----------
const moedaCurta = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', notation: 'compact', maximumFractionDigits: 1 })
const receita = computed(() => seriesStore.serie({ recorte: 'carteira', metrica: 'receita_ativa' }))
const receitaPrincipal = computed(() => receita.value?.metodos[0] ?? null)
const receitaResumo = computed(() => {
  const r = receita.value
  if (!r?.historico.length) return null
  const atual = r.historico.at(-1).valor
  const fim = receitaPrincipal.value?.pontos.at(-1)
  return {
    atual,
    fim,
    variacao: fim && atual ? Math.round((fim.valor / atual - 1) * 100) : null,
    exemploAte: ultimoMesExemplo(r.historico),
  }
})

const d = computed(() => store.dados)
const auth = useAuthStore()

// ---------- Retornos combinados nos atendimentos ----------
const retornoOcupado = ref(null) // id do retorno sendo marcado como feito
const erroRetorno = ref('')
async function retornoFeito(r) {
  retornoOcupado.value = r.id
  erroRetorno.value = ''
  try {
    await store.marcarRetornoFeito(r.id)
  } catch (e) {
    erroRetorno.value = e.message
  } finally {
    retornoOcupado.value = null
  }
}
const atrasados = computed(() => store.retornos.filter((r) => r.atrasado).length)

const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', maximumFractionDigits: 0 })
const numero = new Intl.NumberFormat('pt-BR')
// "2026-11-16" -> "16/11" (meio-dia evita a data voltar um dia por causa do fuso horário)
const data = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit' })
const formatarData = (iso) => (iso ? data.format(new Date(`${iso}T12:00:00`)) : '')
// "2026-11-16T21:40:12" -> "16/11 21:40"
const dataHora = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })
const formatarDataHora = (iso) => (iso ? dataHora.format(new Date(iso)).replace(',', '') : '')
const STATUS_ENVIO = { PROCESSADO: 'processado' }
const pct = (parte, total) => (total ? Math.round((parte / total) * 100) : 0)

const TIPOS = {
  anomalia: { rotulo: 'Anomalia', sinal: true },
  risco: { rotulo: 'Risco', sinal: true },
  oportunidade: { rotulo: 'Oportunidade', sinal: false },
}

const niveis = computed(() => {
  const total = d.value?.clientes.total ?? 0
  return Object.entries(d.value?.clientes.porNivel ?? {}).map(([nivel, qtd]) => ({ nivel, qtd, pct: pct(qtd, total) }))
})
const semNivel = computed(() => {
  const soma = niveis.value.reduce((s, n) => s + n.qtd, 0)
  return (d.value?.clientes.total ?? 0) - soma
})

// A planilha da empresa traz FAIXA de faturamento. Com faixas, o bloco mostra quantos clientes há em cada uma
// (da menor para a maior, ordem que vem do backend); só com valores exatos, mostra a soma por segmento.
const porFaixa = computed(() => (d.value?.faixas?.length ?? 0) > 0)
const faixas = computed(() => {
  const lista = d.value?.faixas ?? []
  const maior = Math.max(1, ...lista.map((f) => f.clientes))
  const total = lista.reduce((s, f) => s + f.clientes, 0)
  return lista.map((f) => ({ ...f, largura: (f.clientes / maior) * 100, pct: pct(f.clientes, total) }))
})
const faturamentoTexto = (c) => (c.faturamento != null ? moeda.format(c.faturamento) : c.faixaFaturamento ?? '—')

const segmentos = computed(() => {
  const lista = d.value?.segmentos ?? []
  const maior = Math.max(1, ...lista.map((s) => s.faturamento))
  return lista.slice(0, 6).map((s) => ({ ...s, largura: (s.faturamento / maior) * 100 }))
})

const contratosPendentes = computed(() => d.value?.contratos.porStatus.find((s) => s.codigo === 0) ?? { quantidade: 0, valor: 0 })

const servicos = computed(() => {
  const lista = d.value?.servicos ?? []
  const maior = Math.max(1, ...lista.map((s) => s.quantidade))
  return lista.slice(0, 5).map((s) => ({ ...s, largura: (s.quantidade / maior) * 100 }))
})

// ---------- gráficos XY ----------
// Tons de um mesmo branco quente, do mais claro (A, o mais importante) ao mais escuro (C).
// Validados com o script do dataviz: ordem de luminosidade, distância entre tons e contraste do tom mais escuro.
const TONS_NIVEL = { A: '#f4f2ed', B: '#979693', C: '#5a5a58' }
const TOM_SERIE = '#bab8b4' // série única

const compacto = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 })
const moedaCompacta = (v) => `R$ ${compacto.format(v)}`

const graficoSegmentos = computed(() => {
  const lista = d.value?.segmentosNivel ?? []
  return {
    categorias: lista.map((s) => s.segmento),
    series: ['A', 'B', 'C'].map((n) => ({ nome: `Nível ${n}`, cor: TONS_NIVEL[n], valores: lista.map((s) => s.porNivel[n] ?? 0) })),
  }
})

const graficoFaixas = computed(() => ({
  categorias: (d.value?.faixas ?? []).map((f) => f.faixa),
  series: [{ nome: 'Clientes', cor: TOM_SERIE, valores: (d.value?.faixas ?? []).map((f) => f.clientes) }],
}))

// "2026-05" -> "mai/26"
const mesCurto = new Intl.DateTimeFormat('pt-BR', { month: 'short', year: '2-digit', timeZone: 'UTC' })
const rotuloMes = (iso) => mesCurto.format(new Date(`${iso}-01T00:00:00Z`)).replace('. de ', '/').replace(' de ', '/').replace('.', '')
const medidaMensal = ref('quantidade') // 'quantidade' | 'valor'
const graficoMensal = computed(() => {
  const meses = d.value?.contratosPorMes ?? []
  const porValor = medidaMensal.value === 'valor'
  return {
    categorias: meses.map((m) => rotuloMes(m.mes)),
    series: [{ nome: porValor ? 'Valor contratado' : 'Contratos', cor: TOM_SERIE, valores: meses.map((m) => (porValor ? m.valor : m.quantidade)) }],
    formatar: porValor ? (v) => moeda.format(v) : (v) => numero.format(v),
    eixo: porValor ? moedaCompacta : (v) => numero.format(v),
  }
})

// Serviços: o consultor escolhe barras (horizontal) ou colunas (vertical).
const formatoServicos = ref('barras')
const graficoServicos = computed(() => {
  const lista = (d.value?.servicos ?? []).slice(0, 8)
  return {
    categorias: lista.map((s) => s.categoria),
    series: [{ nome: 'Clientes', cor: TOM_SERIE, valores: lista.map((s) => s.quantidade) }],
  }
})

const totalInsights = computed(() => Object.values(d.value?.insights.porTipo ?? {}).reduce((a, b) => a + b, 0))
</script>

<template>
  <div class="painel min-h-dvh bg-[var(--black)] text-kairos-white">
    <AppHeader />

    <main class="kairos-container pt-8 pb-16 sm:pt-10">
      <div class="flex flex-wrap items-end justify-between gap-4">
        <h1 class="text-[clamp(1.75rem,3.2vw,2.5rem)] leading-[1.1] font-medium tracking-[-0.035em]">Painel</h1>
        <div class="flex flex-wrap items-center gap-2">
          <label v-if="store.envios.length" class="seletor-recorte">
            <span class="sr-only">Dados do painel</span>
            <select v-model="recorte" class="campo">
              <option value="">Carteira inteira</option>
              <option v-for="e in store.envios" :key="e.id" :value="String(e.id)">{{ rotuloEnvio(e) }}</option>
            </select>
          </label>
          <RouterLink v-if="d && !store.vazio" to="/upload" class="botao-secundario">
            <UploadIcon class="size-4" aria-hidden="true" /> Enviar planilha
          </RouterLink>
        </div>
      </div>

      <!-- De onde vêm os números: a carteira inteira ou uma planilha. -->
      <p v-if="d && envioAtual" class="mt-4 text-sm text-kairos-muted" role="status">
        Mostrando só os clientes de <strong class="font-medium text-kairos-white">{{ envioSelecionado?.nomeArquivo ?? `planilha ${envioAtual}` }}</strong>.
        Os números são os de hoje desses clientes (o cliente é um só na carteira, com os dados do último envio).
        <RouterLink to="/painel" class="link-acao ml-1">Ver a carteira inteira</RouterLink>
      </p>
      <p v-else-if="d && !store.vazio" class="mt-4 text-sm text-kairos-muted">
        Carteira inteira: {{ numero.format(d.clientes.total) }} {{ d.clientes.total === 1 ? 'cliente' : 'clientes' }}<template v-if="store.envios.length">,
        de {{ store.envios.length }} {{ store.envios.length === 1 ? 'planilha' : 'planilhas' }}
        (último envio em {{ formatarDataHora(store.envios[0].data) }})</template>.
      </p>

      <p v-if="d?.dadosDeExemplo" class="mt-4 text-sm text-kairos-muted">
        Este painel inclui dados de exemplo, marcados com “(exemplo)” no nome do cliente.
      </p>

      <!-- Erro de conexão -->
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

      <!-- Carteira vazia -->
      <section v-else-if="d && store.vazio && envioAtual" class="vazio-geral mt-8" aria-labelledby="vazio-titulo">
        <h2 id="vazio-titulo" class="text-xl font-medium">Nenhum cliente ligado a esta planilha</h2>
        <p class="mt-2 max-w-[52ch] text-kairos-muted">
          Esta planilha foi enviada antes de o Kairós registrar quais clientes vieram em cada envio, ou todos os clientes
          dela foram excluídos.
        </p>
        <RouterLink to="/painel" class="botao-secundario mt-6">Ver a carteira inteira</RouterLink>
      </section>
      <section v-else-if="d && store.vazio" class="vazio-geral mt-8" aria-labelledby="vazio-titulo">
        <h2 id="vazio-titulo" class="text-xl font-medium">Nenhum cliente na carteira ainda</h2>
        <p class="mt-2 max-w-[52ch] text-kairos-muted">
          Envie a planilha de clientes. Depois de validada, o painel mostra níveis, faturamento, contratos e os sinais de
          cada cliente.
        </p>
        <RouterLink to="/upload" class="botao-primario mt-6">
          <UploadIcon class="size-4" aria-hidden="true" /> Enviar a primeira planilha
        </RouterLink>
      </section>

      <!-- Bento -->
      <div v-else class="bento mt-6" :aria-busy="store.carregando && !d">
        <!-- Retornos: o que ficou combinado nos atendimentos (atrasados e próximos 7 dias). Some quando não há nenhum. -->
        <section v-if="!envioAtual && store.retornos.length" class="modulo m-retornos" aria-labelledby="t-retornos">
          <header class="modulo-topo">
            <h2 id="t-retornos">Retornos combinados</h2>
            <p class="text-sm text-kairos-muted">
              <span v-if="atrasados" class="text-kairos-blush">{{ atrasados }} {{ atrasados === 1 ? 'atrasado' : 'atrasados' }} · </span>
              próximos 7 dias
            </p>
          </header>
          <ol class="retornos">
            <li v-for="r in store.retornos" :key="r.id">
              <p class="mono" :class="r.atrasado ? 'text-kairos-blush' : 'text-kairos-muted'">
                {{ formatarData(r.retornoEm) }}<span v-if="r.atrasado"> · atrasado</span>
              </p>
              <div class="min-w-0">
                <RouterLink :to="`/clientes/${r.clienteId}`" class="cliente-link font-medium">{{ r.clienteNome }}</RouterLink>
                <p class="mt-1 text-sm text-kairos-muted text-pretty">{{ r.proximoPasso || r.resumo }} · {{ r.autor }}</p>
              </div>
              <button
                v-if="auth.podeEditar"
                type="button"
                class="botao-secundario"
                :disabled="retornoOcupado === r.id"
                @click="retornoFeito(r)"
              >
                Feito
              </button>
            </li>
          </ol>
          <p v-if="erroRetorno" role="alert" class="mt-3 text-sm text-kairos-blush">{{ erroRetorno }}</p>
        </section>

        <!-- Receita mensal: histórico e previsão -->
        <section v-if="!envioAtual && receita?.historico.length" class="modulo m-receita" aria-labelledby="t-receita">
          <header class="modulo-topo">
            <h2 id="t-receita">Receita mensal: histórico e previsão</h2>
            <p v-if="receitaResumo" class="text-sm text-kairos-muted">
              <span class="valor-topo text-kairos-white">{{ moeda.format(receitaResumo.atual) }}</span>
              <template v-if="receitaResumo.fim">
                <span class="mx-2" aria-hidden="true">→</span>
                <span class="mono text-kairos-white">{{ moeda.format(receitaResumo.fim.valor) }}</span>
                em {{ nomeMes(receitaResumo.fim.mes) }}
                <span class="mono" :class="receitaResumo.variacao < 0 ? 'text-kairos-blush' : ''">
                  ({{ receitaResumo.variacao > 0 ? '+' : '' }}{{ receitaResumo.variacao }}%)
                </span>
              </template>
            </p>
          </header>
          <GraficoLinha
            titulo="Receita mensal em contratos ativos: histórico e previsão de 6 meses"
            :linhas="[{ nome: 'Receita mensal', ...receita }]"
            :formatar-valor="(v) => moeda.format(v)"
            :formatar-eixo="(v) => moedaCurta.format(v)"
            :altura="260"
          />
          <p class="mt-3 text-sm text-kairos-muted text-pretty">
            <template v-if="receitaPrincipal">
              Previsão por {{ receitaPrincipal.nome }}, o método que menos errou no teste com os últimos 3 meses
              ({{ receitaPrincipal.erro?.toLocaleString('pt-BR') ?? '—' }}% de erro). A área sombreada é onde a receita fica em 80% dos casos.
            </template>
            <template v-else>
              A previsão aparece com pelo menos 6 meses de histórico (hoje: {{ receita.historico.length }}).
            </template>
            <template v-if="receitaResumo?.exemploAte"> Até {{ nomeMes(receitaResumo.exemploAte) }}, o histórico é de demonstração.</template>
            <RouterLink to="/inteligencia" class="link-acao ml-1">Ver todas as previsões</RouterLink>
          </p>
        </section>

        <!-- Insights -->
        <section class="modulo m-insights" aria-labelledby="t-insights">
          <header class="modulo-topo">
            <h2 id="t-insights">Sinais</h2>
            <ul v-if="d" class="legenda" aria-label="Sinais por tipo">
              <li v-for="(qtd, tipo) in d.insights.porTipo" :key="tipo">
                <span class="ponto" :class="{ sinal: TIPOS[tipo]?.sinal }" aria-hidden="true"></span>
                {{ TIPOS[tipo]?.rotulo ?? tipo }} <span class="mono">{{ qtd }}</span>
              </li>
            </ul>
          </header>

          <template v-if="d">
            <ol v-if="d.insights.recentes.length" class="sinais">
              <li v-for="i in d.insights.recentes" :key="i.id" class="sinal-item">
                <p class="sinal-tipo" :class="{ forte: TIPOS[i.tipo]?.sinal }">
                  <span class="ponto" :class="{ sinal: TIPOS[i.tipo]?.sinal }" aria-hidden="true"></span>
                  {{ TIPOS[i.tipo]?.rotulo ?? i.tipo }}
                </p>
                <div class="min-w-0">
                  <RouterLink v-if="i.clienteId" :to="`/clientes/${i.clienteId}`" class="cliente-link font-medium">{{ i.clienteNome }}</RouterLink>
                  <p v-else class="font-medium">Carteira</p>
                  <p class="mt-1 text-sm text-kairos-muted text-pretty">{{ i.descricao }}</p>
                </div>
                <p class="mono text-kairos-muted">{{ formatarData(i.dataGeracao) }}</p>
              </li>
            </ol>
            <p v-else class="modulo-vazio">
              Nenhum sinal por enquanto. Os sinais aparecem aqui depois que a análise roda sobre os clientes e contratos.
            </p>
            <p v-if="totalInsights > d.insights.recentes.length" class="mt-auto pt-4 text-sm text-kairos-muted">
              Mostrando os {{ d.insights.recentes.length }} mais recentes de {{ totalInsights }}.
              <RouterLink to="/inteligencia" class="link-acao ml-1">Ver todos</RouterLink>
            </p>
          </template>
          <div v-else class="esqueleto" aria-hidden="true"><span v-for="n in 5" :key="n" class="h-14"></span></div>
        </section>

        <!-- Clientes por segmento e nível (colunas empilhadas) -->
        <section class="modulo m-niveis" aria-labelledby="t-niveis">
          <header class="modulo-topo">
            <h2 id="t-niveis">Clientes por segmento e nível</h2>
            <p v-if="d" class="valor-topo">{{ numero.format(d.clientes.total) }}</p>
          </header>
          <template v-if="d">
            <GraficoXY
              v-if="graficoSegmentos.categorias.length"
              titulo="Clientes por segmento, empilhados por nível"
              :categorias="graficoSegmentos.categorias"
              :series="graficoSegmentos.series"
              :altura="230"
            />
            <p v-if="semNivel" class="mt-3 text-sm text-kairos-muted">{{ semNivel }} sem nível definido.</p>
          </template>
          <div v-else class="esqueleto" aria-hidden="true"><span class="h-3"></span><span class="h-40"></span></div>
        </section>

        <!-- Faturamento por segmento -->
        <section class="modulo m-faturamento" aria-labelledby="t-faturamento">
          <header class="modulo-topo">
            <h2 id="t-faturamento">{{ porFaixa ? 'Clientes por faixa de faturamento' : 'Faturamento por segmento' }}</h2>
            <p v-if="d && !porFaixa" class="valor-topo">{{ moeda.format(d.clientes.faturamentoTotal) }}</p>
          </header>
          <template v-if="d && porFaixa">
            <GraficoXY
              titulo="Clientes por faixa de faturamento, da menor para a maior"
              :categorias="graficoFaixas.categorias"
              :series="graficoFaixas.series"
              :altura="230"
            />
          </template>
          <template v-else-if="d">
            <ul v-if="segmentos.length" class="barras">
              <li v-for="s in segmentos" :key="s.nome">
                <div class="barras-linha">
                  <span class="truncate">{{ s.nome }} <span class="text-kairos-muted">· {{ s.clientes }}</span></span>
                  <span class="mono">{{ moeda.format(s.faturamento) }}</span>
                </div>
                <span class="barra" aria-hidden="true"><span :style="{ width: `${s.largura}%` }"></span></span>
              </li>
            </ul>
            <p v-else class="modulo-vazio">Sem faturamento informado nos clientes.</p>
          </template>
          <div v-else class="esqueleto" aria-hidden="true"><span v-for="n in 3" :key="n" class="h-8"></span></div>
        </section>

        <!-- Contratos por mês (colunas no tempo) -->
        <section class="modulo m-mensal" aria-labelledby="t-mensal">
          <header class="modulo-topo">
            <h2 id="t-mensal">Contratos iniciados por mês</h2>
            <div v-if="d" class="alternador" role="radiogroup" aria-label="Medida do gráfico">
              <button type="button" role="radio" :aria-checked="medidaMensal === 'quantidade'" @click="medidaMensal = 'quantidade'">Quantidade</button>
              <button type="button" role="radio" :aria-checked="medidaMensal === 'valor'" @click="medidaMensal = 'valor'">Valor</button>
            </div>
          </header>
          <GraficoXY
            v-if="d"
            :titulo="`${graficoMensal.series[0].nome} nos últimos 12 meses`"
            :categorias="graficoMensal.categorias"
            :series="graficoMensal.series"
            :formatar-valor="graficoMensal.formatar"
            :formatar-eixo="graficoMensal.eixo"
            :inteiros="medidaMensal === 'quantidade'"
            :altura="240"
          />
          <div v-else class="esqueleto" aria-hidden="true"><span class="h-48"></span></div>
        </section>

        <!-- Contratos -->
        <section class="modulo m-contratos" aria-labelledby="t-contratos">
          <header class="modulo-topo">
            <h2 id="t-contratos">Contratos por status</h2>
            <p v-if="d" class="valor-topo">{{ numero.format(d.contratos.total) }}</p>
          </header>
          <template v-if="d">
            <template v-if="d.contratos.total">
              <div class="barra-empilhada" role="img" :aria-label="d.contratos.porStatus.map((s) => `${s.nome}: ${s.quantidade}`).join(', ')">
                <span v-for="s in d.contratos.porStatus" :key="s.codigo" :class="`status-${s.codigo}`" :style="{ flexGrow: s.quantidade }"></span>
              </div>
              <dl class="linhas">
                <div v-for="s in d.contratos.porStatus" :key="s.codigo">
                  <dt><span class="amostra" :class="`status-${s.codigo}`" aria-hidden="true"></span>{{ s.nome }}</dt>
                  <dd><span class="mono">{{ s.quantidade }}</span> <span class="mono text-kairos-muted">{{ moeda.format(s.valor) }}</span></dd>
                </div>
              </dl>
              <p v-if="contratosPendentes.quantidade" class="mt-auto pt-4 text-sm text-kairos-muted">
                <span class="mono text-kairos-white">{{ moeda.format(contratosPendentes.valor) }}</span> aguardando fechamento
                em {{ contratosPendentes.quantidade }} {{ contratosPendentes.quantidade === 1 ? 'contrato pendente' : 'contratos pendentes' }}
              </p>
            </template>
            <p v-else class="modulo-vazio">Nenhum contrato cadastrado.</p>
          </template>
          <div v-else class="esqueleto" aria-hidden="true"><span class="h-3"></span><span v-for="n in 3" :key="n" class="h-6"></span></div>
        </section>

        <!-- Serviços -->
        <section class="modulo m-servicos" aria-labelledby="t-servicos">
          <header class="modulo-topo">
            <h2 id="t-servicos">Serviços mais contratados</h2>
            <div v-if="d && servicos.length" class="alternador" role="radiogroup" aria-label="Tipo de gráfico">
              <button type="button" role="radio" :aria-checked="formatoServicos === 'barras'" @click="formatoServicos = 'barras'">Barras</button>
              <button type="button" role="radio" :aria-checked="formatoServicos === 'colunas'" @click="formatoServicos = 'colunas'">Colunas</button>
            </div>
          </header>
          <template v-if="d">
            <!-- :key troca o gráfico inteiro ao mudar o formato, para a animação de crescimento rodar de novo -->
            <GraficoXY
              v-if="servicos.length"
              :key="formatoServicos"
              titulo="Serviços mais contratados: quantidade de contratações"
              :categorias="graficoServicos.categorias"
              :series="graficoServicos.series"
              :horizontal="formatoServicos === 'barras'"
              :altura="formatoServicos === 'barras' ? Math.max(180, graficoServicos.categorias.length * 34 + 34) : 250"
            />
            <p v-else class="modulo-vazio">Nenhum serviço cadastrado.</p>
          </template>
          <div v-else class="esqueleto" aria-hidden="true"><span v-for="n in 4" :key="n" class="h-6"></span></div>
        </section>

        <!-- Envios -->
        <section class="modulo m-envios" aria-labelledby="t-envios">
          <header class="modulo-topo">
            <h2 id="t-envios">Últimos envios</h2>
          </header>
          <template v-if="d">
            <ul v-if="d.envios.length" class="envios">
              <li v-for="(e, i) in d.envios" :key="i">
                <span class="block truncate">{{ e.nomeArquivo }}</span>
                <span class="mono block text-kairos-muted">
                  {{ formatarDataHora(e.data) }} · {{ e.registros }} {{ e.registros === 1 ? 'registro' : 'registros' }}
                  · {{ STATUS_ENVIO[e.status] ?? e.status?.toLowerCase() }}
                </span>
              </li>
            </ul>
            <p v-else class="modulo-vazio">Nenhuma planilha enviada ainda.</p>
            <RouterLink to="/upload" class="link-acao mt-auto pt-4">
              <UploadIcon class="size-4" aria-hidden="true" /> Enviar planilha
            </RouterLink>
          </template>
          <div v-else class="esqueleto" aria-hidden="true"><span v-for="n in 3" :key="n" class="h-6"></span></div>
        </section>

        <!-- Maiores clientes -->
        <section class="modulo m-clientes" aria-labelledby="t-clientes">
          <header class="modulo-topo">
            <h2 id="t-clientes">Maiores clientes</h2>
            <RouterLink v-if="d" to="/clientes" class="link-acao">Ver todos</RouterLink>
          </header>
          <div v-if="d" class="tabela-wrap">
            <table class="tabela">
              <thead>
                <tr>
                  <th scope="col">Cliente</th>
                  <th scope="col" class="col-larga">Segmento</th>
                  <th scope="col" class="col-larga">Nível</th>
                  <th scope="col" class="direita">Faturamento</th>
                  <th scope="col" class="direita col-larga">Contratos ativos</th>
                  <th scope="col" class="direita col-larga">Sinais</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="c in d.maioresClientes" :key="c.id">
                  <th scope="row" class="cliente font-medium">
                    <RouterLink :to="`/clientes/${c.id}`" class="cliente-link block">{{ c.nome }}</RouterLink>
                    <span class="sub">
                      {{ c.segmento }} · nível {{ c.nivel ?? '—' }}
                      <span v-if="c.insights" :class="{ 'text-kairos-blush': c.sinaisCriticos }">· {{ c.insights }} {{ c.insights === 1 ? 'sinal' : 'sinais' }}</span>
                    </span>
                  </th>
                  <td class="text-kairos-muted col-larga">{{ c.segmento }}</td>
                  <td class="mono col-larga">{{ c.nivel ?? '—' }}</td>
                  <td class="direita" :class="{ mono: c.faturamento != null }">{{ faturamentoTexto(c) }}</td>
                  <td class="mono direita col-larga">{{ c.contratosAtivos }}</td>
                  <td class="mono direita col-larga" :class="c.sinaisCriticos ? 'text-kairos-blush' : c.insights ? 'text-kairos-white' : 'text-kairos-muted'">{{ c.insights }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-else class="esqueleto" aria-hidden="true"><span v-for="n in 5" :key="n" class="h-8"></span></div>
        </section>
      </div>
    </main>
  </div>
</template>

<style scoped>
.seletor-recorte {
  display: block;
  min-width: 0;
}
.seletor-recorte .campo {
  max-width: min(22rem, 100%);
  text-overflow: ellipsis;
}
.painel {
  font-variant-numeric: tabular-nums;
}
.mono {
  font-family: var(--font-mono);
  font-size: 0.85rem;
}

/* Nome do cliente que leva ao detalhe: discreto em repouso, sublinhado no hover/foco. */
.cliente-link {
  text-decoration: underline;
  text-decoration-color: transparent;
  text-underline-offset: 0.25em;
  transition: text-decoration-color 0.2s var(--ease-out);
}
.cliente-link:hover,
.cliente-link:focus-visible {
  text-decoration-color: rgba(244, 242, 237, 0.5);
}

/* A placa: grade de 12 colunas; o fundo da grade aparece só no gap de 1px e vira a linha divisória. */
.bento {
  display: grid;
  grid-template-columns: repeat(12, minmax(0, 1fr));
  gap: 1px;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 0.7rem;
  background: var(--line);
}
.modulo {
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: 1.5rem;
  background: var(--black-soft);
}
.m-retornos,
.m-receita { grid-column: span 12; }
.m-insights { grid-column: span 7; grid-row: span 2; }

/* Retornos: data | cliente e o combinado | botão "Feito". */
.retornos li {
  display: grid;
  grid-template-columns: 9.5rem minmax(0, 1fr) auto;
  align-items: start;
  gap: 0.5rem 1.25rem;
  padding-block: 0.8rem;
  border-top: 1px solid var(--line);
}
.retornos li:first-child {
  padding-top: 0;
  border-top: 0;
}
@media (max-width: 37.4375em) {
  .retornos li {
    grid-template-columns: minmax(0, 1fr) auto;
  }
  .retornos li > p:first-child {
    grid-column: 1 / -1;
  }
}
.m-niveis,
.m-faturamento { grid-column: span 5; }
.m-mensal,
.m-servicos { grid-column: span 8; }
.m-contratos,
.m-envios { grid-column: span 4; }
.m-clientes { grid-column: span 12; }

/* Alternador de formato/medida do gráfico (dois botões que funcionam como rádio). */
.alternador {
  display: inline-flex;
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

@media (max-width: 74.9375em) {
  .m-insights { grid-column: span 12; grid-row: auto; }
  .m-niveis,
  .m-faturamento { grid-column: span 6; }
  .m-mensal,
  .m-servicos { grid-column: span 7; }
  .m-contratos,
  .m-envios { grid-column: span 5; }
}
@media (max-width: 56.1875em) {
  .bento > .modulo { grid-column: span 12; }
  .modulo { padding: 1.25rem; }
}

.modulo-topo {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 0.5rem 1rem;
  margin-bottom: 1.25rem;
}
.modulo-topo h2 {
  font-size: 1rem;
  font-weight: 500;
}
.valor-topo {
  font-family: var(--font-mono);
  font-size: 1.3rem;
  line-height: 1;
  letter-spacing: -0.02em;
}
.modulo-vazio {
  color: var(--muted);
  font-size: 0.875rem;
  text-wrap: pretty;
}

/* Sinais */
.legenda {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem 1rem;
  font-size: 0.85rem;
  color: var(--muted);
}
.legenda li {
  display: inline-flex;
  align-items: center;
  gap: 0.4rem;
}
.ponto {
  display: inline-block;
  width: 0.45rem;
  height: 0.45rem;
  border-radius: 50%;
  background: var(--muted);
}
.ponto.sinal {
  background: var(--blush);
}
.sinais {
  display: grid;
}
.sinal-item {
  display: grid;
  grid-template-columns: 7.5rem minmax(0, 1fr) auto;
  gap: 0.25rem 1rem;
  padding-block: 0.9rem;
  border-top: 1px solid var(--line);
}
.sinal-item:first-child {
  border-top: 0;
  padding-top: 0;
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
@media (max-width: 37.4375em) {
  .sinal-item {
    grid-template-columns: minmax(0, 1fr) auto;
  }
  .sinal-item > div {
    grid-column: 1 / -1;
    grid-row: 2;
  }
}

/* Distribuições monocromáticas: nível A mais claro, C mais escuro. */
.barra-empilhada {
  display: flex;
  gap: 2px;
  height: 0.75rem;
  overflow: hidden;
  border-radius: 0.25rem;
}
.barra-empilhada > span {
  flex-basis: 0;
  min-width: 2px;
}
.nivel-A, .status-1 { background: var(--white); }
.nivel-B, .status-0 { background: rgba(244, 242, 237, 0.55); }
.nivel-C, .status-2 { background: rgba(244, 242, 237, 0.22); }

.niveis {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 1rem;
  margin-top: 1.25rem;
}
.niveis dt,
.linhas dt {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  font-size: 0.85rem;
  color: var(--muted);
}
.niveis dd {
  margin-top: 0.35rem;
}
.niveis dd .mono {
  font-size: 1.3rem;
}
.amostra {
  width: 0.6rem;
  height: 0.6rem;
  border-radius: 0.25rem;
}
.linhas {
  display: grid;
  margin-top: 1rem;
}
.linhas > div {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 1rem;
  padding-block: 0.55rem;
  border-top: 1px solid var(--line);
}
.linhas > div:first-child {
  border-top: 0;
}
.linhas dd {
  display: flex;
  gap: 0.75rem;
}

.barras {
  display: grid;
  gap: 0.85rem;
}
.barras-linha {
  display: flex;
  justify-content: space-between;
  gap: 1rem;
  font-size: 0.875rem;
}
.barra {
  display: block;
  height: 0.35rem;
  margin-top: 0.4rem;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.06);
}
.barra > span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: rgba(244, 242, 237, 0.75);
}

.envios {
  display: grid;
}
.envios li {
  display: grid;
  gap: 0.2rem;
  padding-block: 0.6rem;
  border-top: 1px solid var(--line);
  font-size: 0.875rem;
}
.envios li:first-child {
  border-top: 0;
  padding-top: 0;
}

.tabela-wrap {
  margin-inline: -1.5rem;
  margin-bottom: -1.5rem;
  overflow-x: auto;
}
.tabela {
  width: 100%;
  min-width: 44rem;
  border-collapse: collapse;
  font-size: 0.875rem;
}
.tabela th,
.tabela td {
  padding: 0.7rem 1.5rem;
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
.tabela .sub {
  display: none;
  margin-top: 0.15rem;
  font-size: 0.85rem;
  font-weight: 400;
  color: var(--muted);
}
@media (max-width: 56.1875em) {
  .tabela-wrap {
    margin-inline: -1.25rem;
    margin-bottom: -1.25rem;
  }
  .tabela th,
  .tabela td {
    padding-inline: 1.25rem;
  }
}
/* Até 959px o módulo não tem largura para as 6 colunas (no tablet a de Contratos ficava cortada):
   segmento, nível e sinais passam para a linha de baixo do nome, como no celular. */
@media (max-width: 59.9375em) {
  .tabela {
    min-width: 0;
  }
  .tabela .col-larga {
    display: none;
  }
  .tabela .sub {
    display: block;
  }
}
@media (max-width: 37.4375em) {
  .tabela .cliente {
    max-width: 12rem;
    white-space: normal;
  }
  /* "360 mil a 4,8 milhões" quebra em duas linhas em vez de empurrar a tabela para fora em 320px */
  .tabela td.direita {
    white-space: normal;
  }
}

.esqueleto {
  display: grid;
  gap: 0.75rem;
}
.esqueleto > span {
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

.vazio-geral {
  padding: clamp(2rem, 6vw, 4rem);
  border: 1px solid var(--line);
  border-radius: 0.7rem;
  background: var(--black-soft);
}

.painel :deep(*) {
  scrollbar-color: rgba(255, 255, 255, 0.22) transparent;
  scrollbar-width: thin;
}
.barra-empilhada,
.barra > span {
  transform-origin: left center;
  animation: crescer 0.6s var(--ease-out) both;
}
@keyframes crescer {
  from {
    transform: scaleX(0);
  }
}
@media (prefers-reduced-motion: reduce) {
  .esqueleto > span,
  .barra-empilhada,
  .barra > span {
    animation: none;
  }
}
</style>
