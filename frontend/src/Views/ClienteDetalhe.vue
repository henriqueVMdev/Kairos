<script setup>
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { ArrowLeft, Pencil, Plus, RotateCw, LoaderCircle, Trash2, X, Check } from 'lucide-vue-next'
import AppHeader from '../Components/AppHeader.vue'
import GraficoArea from '../Components/GraficoArea.vue'
import AtendimentoCliente from '../Components/AtendimentoCliente.vue'
import { nomeMes, ultimoMesExemplo } from '../lib/series.js'
import { useClientesStore } from '../Stores/clientesStore.js'
import { useAuthStore } from '../Stores/authStore.js'

const props = defineProps({ id: { type: String, required: true } })
const store = useClientesStore()
const auth = useAuthStore()
const router = useRouter()
const c = computed(() => store.detalhe)
// Título da aba com o nome do cliente (enquanto carrega, o router deixa "Cliente — Kairos").
watch(() => c.value?.nome, (nome) => { if (nome) document.title = `${nome} — Kairos` })

// ---------- Análise do negócio do cliente (GET /api/clientes/{id}/analise) ----------
const a = computed(() => store.analise)
const moedaCurta = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', notation: 'compact', maximumFractionDigits: 1 })
const numeroFmt = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 })
// 0.0523 -> "5,2%" (casas = quantas casas decimais no máximo)
const pctFmt = (fracao, casas = 1) => `${(fracao * 100).toLocaleString('pt-BR', { maximumFractionDigits: casas })}%`
// Variação com sinal: "+4,2%" / "−3,1%" (o menos tipográfico é mais legível que o hífen).
const variacaoFmt = (fracao) => `${fracao > 0 ? '+' : fracao < 0 ? '−' : ''}${pctFmt(Math.abs(fracao))}`
const razao = (agora, antes) => (antes > 0 ? agora / antes - 1 : null)

// Resumo: variação da receita nos últimos 3 meses (pela evolução mensal).
const variacao3m = computed(() => {
  const e = a.value?.evolucao ?? []
  return e.length >= 4 ? razao(e.at(-1).receita, e.at(-4).receita) : null
})

// Evolução: períodos como num terminal de preços. +1 ponto para a variação cobrir N meses inteiros.
const PERIODOS = [
  { id: '6m', rotulo: '6M', meses: 6 },
  { id: '1a', rotulo: '1A', meses: 12 },
  { id: 'tudo', rotulo: 'Tudo', meses: Infinity },
]
const periodo = ref('1a')
const foco = ref(null) // índice do mês apontado no gráfico (null = o último)
const evolucao = computed(() => {
  const e = a.value?.evolucao ?? []
  const meses = PERIODOS.find((p) => p.id === periodo.value).meses
  return meses === Infinity ? e : e.slice(-(meses + 1))
})
watch(periodo, () => (foco.value = null))
const pontoFoco = computed(() => evolucao.value[foco.value ?? evolucao.value.length - 1])
const variacaoPeriodo = computed(() =>
  evolucao.value.length > 1 ? razao(pontoFoco.value.receita, evolucao.value[0].receita) : null
)
const exemploAte = computed(() => ultimoMesExemplo(a.value?.evolucao ?? []))
const pontosEvolucao = computed(() => evolucao.value.map((p) => ({ mes: p.mes, valor: p.receita })))
// Mediana dos pares como referência; se ela for zero o tempo todo (pares sem receita), a linha não diz nada.
const referenciaEvolucao = computed(() => {
  const ref = evolucao.value.filter((p) => p.medianaPares != null).map((p) => ({ mes: p.mes, valor: p.medianaPares }))
  return ref.some((p) => p.valor > 0) ? ref : []
})

// Pares: posição de um valor na régua (0% = menor do grupo, 100% = maior).
const naRegua = (m, valor) => (m.maximo > m.minimo ? ((valor - m.minimo) / (m.maximo - m.minimo)) * 100 : 50)
const valorMetrica = (m, valor) => (m.unidade === 'moeda' ? moeda.format(valor) : numeroFmt.format(valor))

// Com menos de 3 pares, mediana e potencial dizem pouco (mesmo limite do ClienteAnaliseService).
const MINIMO_PARES = 3
const poucosPares = computed(() => (a.value?.pares.quantidade ?? 0) < MINIMO_PARES)
// Texto da célula "Potencial" quando não há valor a mostrar.
const potencialTexto = computed(() => {
  const r = a.value?.resumo
  if (!r) return ''
  if (poucosPares.value) return 'poucos pares'
  if (r.participacaoFaturamento == null) return 'sem faturamento'
  if (r.participacaoPares != null && r.participacaoFaturamento > r.participacaoPares) return 'acima dos pares'
  return 'no nível dos pares'
})

// Serviço vira "oferecer" só quando metade ou mais dos pares contrata: com menos, é exceção, não oportunidade.
const OPORTUNIDADE_MINIMA = 0.5
const ehOportunidade = (s) => !s.clienteTem && s.totalPares > 0 && s.paresComServico / s.totalPares >= OPORTUNIDADE_MINIMA

// ---------- exclusões ----------
// confirm() é a caixa de confirmação nativa do navegador: simples, acessível e impossível de ignorar.
// Excluir não tem volta, então sempre pergunta antes.
const erroExclusao = ref('')
const excluindo = ref('') // qual item está sendo apagado: 'cliente', 'contrato-7', 'servico-12'

async function excluir(chave, pergunta, acao) {
  if (!window.confirm(pergunta)) return
  erroExclusao.value = ''
  excluindo.value = chave
  try {
    await acao()
  } catch (e) {
    erroExclusao.value = e.message
  } finally {
    excluindo.value = ''
  }
}

function excluirCliente() {
  const qtd = c.value.contratos.length
  excluir(
    'cliente',
    `Excluir ${c.value.nome}?\n\n` +
      (qtd ? `${qtd} ${qtd === 1 ? 'contrato' : 'contratos'}, serviços e sinais dele também serão apagados. ` : '') +
      'Isso não pode ser desfeito.',
    async () => {
      await store.excluirCliente(props.id)
      router.push('/clientes')
    }
  )
}

function excluirContrato(ct) {
  excluir(
    `contrato-${ct.id}`,
    `Excluir o contrato de ${moeda.format(ct.valor)}?\n\nOs serviços e sinais deste contrato também serão apagados. O cliente continua.`,
    () => store.excluirContrato(props.id, ct.id)
  )
}

function excluirServico(sv) {
  excluir(`servico-${sv.id}`, `Remover o serviço "${sv.nome}" deste contrato?`, () => store.excluirServico(props.id, sv.id))
}


// ---------- formatação ----------
const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', maximumFractionDigits: 0 })
const decimal = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 })
const dataCurta = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit' })
const dataLonga = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric' })
const dia = (iso, fmt = dataLonga) => (iso ? fmt.format(new Date(`${iso}T12:00:00`)) : '—')
// Data de hoje no fuso do navegador (toISOString usaria UTC: depois das 21h no Brasil já seria "amanhã").
const hojeISO = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

const STATUS = [
  { codigo: 0, nome: 'Pendente' },
  { codigo: 1, nome: 'Ativo' },
  { codigo: 2, nome: 'Encerrado' },
]
const TIPOS = { anomalia: 'Anomalia', risco: 'Risco', oportunidade: 'Oportunidade' }
const critico = (tipo) => tipo === 'anomalia' || tipo === 'risco'
const CATEGORIAS = ['Consultoria', 'Treinamento', 'Auditoria', 'Suporte']

// ---------- posição no segmento ----------
// Posição no segmento. Cada ponto traz "valor" (faturamento exato ou referência da faixa) e "faixa" (o texto).
// Com faixas, os rótulos mostram a faixa, não um valor em reais que a planilha nunca informou.
const usaFaixa = computed(() => c.value?.faturamento == null && !!c.value?.faixaFaturamento)
const posicao = computed(() => {
  const p = c.value?.posicao
  if (!p || !p.clientes.length) return null
  const valores = p.clientes.map((x) => x.valor)
  let min = Math.min(...valores)
  let max = Math.max(...valores)
  const pontoMin = p.clientes.find((x) => x.valor === min)
  const pontoMax = p.clientes.find((x) => x.valor === max)
  if (min === max) {
    min -= 1
    max += 1
  }
  // escala: valor -> posição horizontal em % (com 4% de margem em cada lado)
  const x = (v) => 4 + ((v - min) / (max - min)) * 92
  const mediana = p.mediana
  const eu = p.clientes.find((pt) => pt.id === c.value.id)
  // Rótulo de um valor: a faixa do cliente mais próximo (modo faixa) ou o valor em reais.
  const rotulo = (valor, ponto) => {
    if (!usaFaixa.value) return moeda.format(valor)
    const alvo = ponto ?? p.clientes.reduce((a, b) => (Math.abs(b.valor - valor) < Math.abs(a.valor - valor) ? b : a))
    return alvo.faixa ?? moeda.format(valor)
  }

  let comparacao = ''
  if (eu && mediana) {
    const razao = eu.valor / mediana
    const seg = c.value.segmento
    if (usaFaixa.value) {
      comparacao = razao > 1.05 ? `faixa acima da mediana de ${seg}` : razao < 0.95 ? `faixa abaixo da mediana de ${seg}` : `mesma faixa da mediana de ${seg}`
    } else if (razao >= 1.05) comparacao = `${decimal.format(razao)}× a mediana de ${seg}`
    else if (razao <= 0.95) comparacao = `${Math.round((1 - razao) * 100)}% abaixo da mediana de ${seg}`
    else comparacao = `na mediana de ${seg}`
  }
  return {
    pontos: p.clientes.map((pt) => ({ ...pt, x: x(pt.valor), eu: pt.id === c.value.id })),
    medianaX: mediana == null ? null : x(mediana),
    medianaRotulo: mediana == null ? '' : rotulo(mediana),
    minRotulo: rotulo(pontoMin.valor, pontoMin),
    maxRotulo: rotulo(pontoMax.valor, pontoMax),
    poucos: p.clientes.length < 4,
    comparacao,
  }
})
const faturamentoTexto = computed(() =>
  c.value?.faturamento != null ? moeda.format(c.value.faturamento) : c.value?.faixaFaturamento ?? '—'
)

const sinaisDoContrato = (contratoId) => (c.value?.insights ?? []).filter((i) => i.contratoId === contratoId)

// ---------- editar cliente ----------
const editando = ref(false)
const salvandoCliente = ref(false)
const form = reactive({ nome: '', email: '', telefone: '', segmento: '', nivel: '', faturamento: '', faixaFaturamento: '' })
const errosForm = reactive({ nome: '', email: '', segmento: '', faturamento: '', geral: '' })
const campoNome = ref(null)

function abrirEdicao() {
  Object.assign(form, {
    nome: c.value.nome,
    email: c.value.email ?? '',
    telefone: c.value.telefone ?? '',
    segmento: c.value.segmento,
    nivel: c.value.nivel ?? '',
    faturamento: c.value.faturamento ?? '',
    faixaFaturamento: c.value.faixaFaturamento ?? '',
  })
  Object.keys(errosForm).forEach((k) => (errosForm[k] = ''))
  editando.value = true
  nextTick(() => campoNome.value?.focus())
}

// Leva o foco ao primeiro campo com erro (quem usa teclado ou leitor de tela chega direto na mensagem).
function focarPrimeiroErro() {
  const ordem = [['nome', 'f-nome'], ['email', 'f-email'], ['segmento', 'f-seg'], ['faturamento', 'f-fat']]
  const primeiro = ordem.find(([campo]) => errosForm[campo])
  nextTick(() => document.getElementById(primeiro?.[1])?.focus())
}

function validarForm() {
  errosForm.nome = form.nome.trim() ? '' : 'Informe o nome.'
  errosForm.segmento = form.segmento.trim() ? '' : 'Informe o segmento.'
  // E-mail é opcional (a planilha não traz), mas, se preenchido, precisa ser válido.
  errosForm.email = !form.email.trim()
    ? ''
    : /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(form.email.trim())
      ? ''
      : 'E-mail incompleto. Use o formato nome@dominio.com.'
  errosForm.faturamento = form.faturamento !== '' && Number(form.faturamento) < 0 ? 'Faturamento não pode ser negativo.' : ''
  return !errosForm.nome && !errosForm.segmento && !errosForm.email && !errosForm.faturamento
}

async function salvarCliente() {
  errosForm.geral = ''
  if (!validarForm()) {
    focarPrimeiroErro()
    return
  }
  salvandoCliente.value = true
  try {
    await store.editarCliente(props.id, {
      ...form,
      faturamento: form.faturamento === '' ? null : Number(form.faturamento),
      nivel: form.nivel || null,
    })
    editando.value = false
  } catch (e) {
    // 409 = e-mail já usado por outro cliente: a mensagem vai para o campo de e-mail.
    if (e.status === 409) {
      errosForm.email = e.message
      focarPrimeiroErro()
    } else errosForm.geral = e.message
  } finally {
    salvandoCliente.value = false
  }
}

// ---------- status do contrato ----------
const statusSalvando = ref(null)
const erroStatus = reactive({})
async function mudarStatus(contrato, evento) {
  const novo = Number(evento.target.value)
  statusSalvando.value = contrato.id
  erroStatus[contrato.id] = ''
  try {
    await store.mudarStatus(props.id, contrato.id, novo)
  } catch (e) {
    evento.target.value = contrato.status // volta o seletor para o valor que está no banco
    erroStatus[contrato.id] = e.message
  } finally {
    statusSalvando.value = null
  }
}

// ---------- novo contrato ----------
const criandoContrato = ref(false)
const salvandoContrato = ref(false)
const formContrato = reactive({ valor: '', dataInicio: '', status: 0, erro: '' })
const campoValor = ref(null)
function abrirNovoContrato() {
  Object.assign(formContrato, { valor: '', dataInicio: hojeISO(), status: 0, erro: '' })
  criandoContrato.value = true
  nextTick(() => campoValor.value?.focus())
}
async function salvarContrato() {
  if (!(Number(formContrato.valor) > 0)) {
    formContrato.erro = 'Informe um valor maior que zero.'
    return
  }
  salvandoContrato.value = true
  formContrato.erro = ''
  try {
    await store.novoContrato(props.id, {
      valor: Number(formContrato.valor),
      dataInicio: formContrato.dataInicio || null,
      status: Number(formContrato.status),
    })
    criandoContrato.value = false
  } catch (e) {
    formContrato.erro = e.message
  } finally {
    salvandoContrato.value = false
  }
}

// ---------- novo serviço (um formulário aberto por vez) ----------
const servicoAberto = ref(null) // id do contrato
const salvandoServico = ref(false)
const formServico = reactive({ categoria: '', nome: '', descricao: '', erro: '' })
function abrirServico(contratoId) {
  Object.assign(formServico, { categoria: '', nome: '', descricao: '', erro: '' })
  servicoAberto.value = contratoId
  nextTick(() => document.getElementById(`servico-categoria-${contratoId}`)?.focus())
}
async function salvarServico(contratoId) {
  if (!formServico.categoria.trim() || !formServico.nome.trim()) {
    formServico.erro = 'Informe a categoria e o nome do serviço.'
    return
  }
  salvandoServico.value = true
  formServico.erro = ''
  try {
    await store.novoServico(props.id, contratoId, { ...formServico })
    servicoAberto.value = null
  } catch (e) {
    formServico.erro = e.message
  } finally {
    salvandoServico.value = false
  }
}

// ---------- recalcular sinais ----------
const recalculando = ref(false)
const recalculo = ref({ erro: '', feito: false })
async function recalcular() {
  recalculando.value = true
  recalculo.value = { erro: '', feito: false }
  try {
    await store.recalcularSinais(props.id)
    recalculo.value = { erro: '', feito: true }
  } catch (e) {
    recalculo.value = { erro: e.message, feito: false }
  } finally {
    recalculando.value = false
  }
}

function fecharFormularios() {
  editando.value = false
  criandoContrato.value = false
  servicoAberto.value = null
  recalculo.value = { erro: '', feito: false }
}

// Fica no fim do script: com immediate, roda já na criação e usa os refs declarados acima.
// Trocar de cliente (/clientes/4 -> /clientes/7) reaproveita o componente, por isso o watch no id.
watch(
  () => props.id,
  (id) => {
    fecharFormularios()
    store.carregarDetalhe(id)
  },
  { immediate: true }
)
</script>

<template>
  <div class="detalhe min-h-dvh bg-[var(--black)] text-kairos-white">
    <AppHeader />

    <main class="kairos-container pt-6 pb-16 sm:pt-8">
      <RouterLink to="/clientes" class="voltar"><ArrowLeft class="size-4" aria-hidden="true" /> Clientes</RouterLink>

      <!-- Não encontrado -->
      <section v-if="store.naoEncontrado" class="vazio mt-6">
        <h1 class="text-xl font-medium">Cliente não encontrado</h1>
        <p class="mt-2 text-kairos-muted">Ele pode ter sido removido, ou o endereço está incompleto.</p>
        <RouterLink to="/clientes" class="botao-secundario mt-6">Ver todos os clientes</RouterLink>
      </section>

      <!-- Erro de conexão -->
      <div
        v-else-if="store.erroDetalhe"
        role="alert"
        class="mt-6 flex flex-wrap items-center justify-between gap-4 rounded-[0.7rem] border border-kairos-blush/40 bg-kairos-blush/[0.06] px-5 py-4"
      >
        <p class="text-sm text-kairos-blush">{{ store.erroDetalhe }}</p>
        <button type="button" class="botao-secundario" @click="store.carregarDetalhe(id)">
          <RotateCw class="size-4" aria-hidden="true" /> Tentar de novo
        </button>
      </div>

      <!-- Carregando -->
      <div v-else-if="!c" class="placa mt-4" aria-busy="true">
        <div class="modulo m-topo"><span class="esq h-10 w-2/3"></span><span class="esq mt-3 h-4 w-1/2"></span></div>
        <div class="modulo m-sinais"><span v-for="n in 3" :key="n" class="esq mb-3 h-12"></span></div>
        <div class="modulo m-posicao"><span class="esq h-24"></span></div>
        <div class="modulo m-contratos"><span v-for="n in 2" :key="n" class="esq mb-3 h-16"></span></div>
      </div>

      <div v-else class="placa mt-4">
        <p
          v-if="erroExclusao"
          role="alert"
          class="modulo m-topo text-sm text-kairos-blush"
        >
          {{ erroExclusao }}
        </p>
        <!-- Cabeçalho / edição -->
        <section class="modulo m-topo" aria-labelledby="cliente-nome">
          <template v-if="!editando">
            <div class="flex flex-wrap items-start justify-between gap-4">
              <div class="min-w-0">
                <h1 id="cliente-nome" class="text-[clamp(1.6rem,3vw,2.25rem)] leading-[1.1] font-medium tracking-[-0.035em] text-balance">
                  {{ c.nome }}
                </h1>
                <dl class="meta mt-3">
                  <div><dt>Código</dt><dd class="mono">{{ c.codigo ?? '—' }}</dd></div>
                  <div><dt>Consultor</dt><dd>{{ c.consultor ?? '—' }}</dd></div>
                  <div><dt>Segmento</dt><dd>{{ c.segmento }}</dd></div>
                  <div><dt>Nível</dt><dd class="mono">{{ c.nivel ?? '—' }}</dd></div>
                  <div><dt>{{ c.faturamento != null ? 'Faturamento' : 'Faixa de faturamento' }}</dt><dd :class="{ mono: c.faturamento != null }">{{ faturamentoTexto }}</dd></div>
                  <div v-if="c.email"><dt>E-mail</dt><dd><a :href="`mailto:${c.email}`" class="link-acao">{{ c.email }}</a></dd></div>
                  <div v-if="c.telefone"><dt>Telefone</dt><dd class="mono">{{ c.telefone }}</dd></div>
                  <div><dt>Cliente desde</dt><dd class="mono">{{ dia(c.dataCadastro) }}</dd></div>
                </dl>
                <div v-if="c.servicosPlanilha.length" class="servicos-planilha mt-4">
                  <p class="rotulo">Serviços contratados</p>
                  <ul>
                    <li v-for="sv in c.servicosPlanilha" :key="sv.id">{{ sv.nome }}</li>
                  </ul>
                </div>
              </div>
              <div class="flex flex-wrap gap-2">
                <button type="button" class="botao-secundario" @click="abrirEdicao">
                  <Pencil class="size-4" aria-hidden="true" /> Editar
                </button>
                <button v-if="auth.podeEditar" type="button" class="botao-secundario" :disabled="excluindo === 'cliente'" @click="excluirCliente">
                  <LoaderCircle v-if="excluindo === 'cliente'" class="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
                  <Trash2 v-else class="size-4" aria-hidden="true" /> Excluir
                </button>
              </div>
            </div>
          </template>

          <form v-else class="edicao" novalidate @submit.prevent="salvarCliente" @keydown.esc="editando = false">
            <h1 id="cliente-nome" class="text-lg font-medium">Editar cliente</h1>
            <div class="edicao-campos mt-4">
              <div class="col-span-2">
                <label class="rotulo" for="f-nome">Nome</label>
                <input id="f-nome" ref="campoNome" v-model="form.nome" class="campo" :aria-invalid="!!errosForm.nome" aria-describedby="e-nome" />
                <p v-if="errosForm.nome" id="e-nome" class="erro-campo">{{ errosForm.nome }}</p>
              </div>
              <div>
                <label class="rotulo" for="f-email">E-mail (opcional)</label>
                <input id="f-email" v-model="form.email" type="email" class="campo" :aria-invalid="!!errosForm.email" aria-describedby="e-email" />
                <p v-if="errosForm.email" id="e-email" class="erro-campo">{{ errosForm.email }}</p>
              </div>
              <div>
                <label class="rotulo" for="f-tel">Telefone</label>
                <input id="f-tel" v-model="form.telefone" type="tel" class="campo" />
              </div>
              <div>
                <label class="rotulo" for="f-seg">Segmento</label>
                <input id="f-seg" v-model="form.segmento" class="campo" list="segmentos" :aria-invalid="!!errosForm.segmento" aria-describedby="e-seg" />
                <datalist id="segmentos">
                  <option v-for="s in ['Indústria', 'Comércio', 'Serviços']" :key="s" :value="s"></option>
                </datalist>
                <p v-if="errosForm.segmento" id="e-seg" class="erro-campo">{{ errosForm.segmento }}</p>
              </div>
              <div>
                <label class="rotulo" for="f-nivel">Nível</label>
                <select id="f-nivel" v-model="form.nivel" class="campo">
                  <option value="">Sem nível</option>
                  <option v-for="n in ['A', 'B', 'C']" :key="n" :value="n">{{ n }}</option>
                </select>
              </div>
              <div>
                <label class="rotulo" for="f-faixa">Faixa de faturamento</label>
                <input id="f-faixa" v-model="form.faixaFaturamento" class="campo" placeholder="Ex.: 360 mil a 4,8 milhões" />
              </div>
              <div>
                <label class="rotulo" for="f-fat">Faturamento exato (R$, opcional)</label>
                <input id="f-fat" v-model="form.faturamento" type="number" min="0" step="0.01" inputmode="decimal" class="campo mono" :aria-invalid="!!errosForm.faturamento" aria-describedby="e-fat" />
                <p v-if="errosForm.faturamento" id="e-fat" class="erro-campo">{{ errosForm.faturamento }}</p>
              </div>
            </div>
            <p v-if="errosForm.geral" role="alert" class="erro-campo mt-4">{{ errosForm.geral }}</p>
            <div class="mt-5 flex gap-2">
              <button type="submit" class="botao-primario" :disabled="salvandoCliente">
                {{ salvandoCliente ? 'Salvando…' : 'Salvar' }}
              </button>
              <button type="button" class="botao-secundario" @click="editando = false">Cancelar</button>
            </div>
          </form>
        </section>

        <!-- Resumo do negócio: faixa de cotação -->
        <section v-if="a" class="modulo m-resumo" aria-label="Resumo do negócio do cliente">
          <dl class="cotacao">
            <div class="cotacao-principal">
              <dt>
                Receita mensal
                <template v-if="a.resumo.origemReceita === 'estimada'">
                  · <RouterLink to="/precos" class="origem-link">estimada pelos preços</RouterLink>
                </template>
                <template v-else-if="a.resumo.origemReceita === 'planilha'"> · valor da planilha</template>
              </dt>
              <dd>
                <span class="cotacao-valor">{{ moeda.format(a.resumo.receitaMensal) }}</span>
                <span v-if="variacao3m !== null" class="variacao" :class="{ queda: variacao3m < 0 }">
                  {{ variacaoFmt(variacao3m) }}<span class="variacao-prazo">3M</span>
                </span>
              </dd>
            </div>
            <div>
              <dt>Da receita da carteira</dt>
              <dd class="mono">{{ pctFmt(a.resumo.participacaoCarteira) }}</dd>
            </div>
            <div>
              <dt>Fatia do faturamento</dt>
              <dd v-if="a.resumo.participacaoFaturamento != null">
                <span class="mono">{{ pctFmt(a.resumo.participacaoFaturamento, 2) }}</span>
                <span v-if="a.resumo.participacaoPares != null" class="cotacao-ref">pares {{ pctFmt(a.resumo.participacaoPares, 2) }}</span>
              </dd>
              <dd v-else class="cotacao-ref">sem faturamento</dd>
            </div>
            <div>
              <dt>Potencial</dt>
              <dd v-if="a.resumo.potencialMensal > 0 && !poucosPares" class="mono text-kairos-white">+{{ moeda.format(a.resumo.potencialMensal) }}<span class="cotacao-ref">/mês</span></dd>
              <dd v-else class="cotacao-ref">{{ potencialTexto }}</dd>
            </div>
            <div>
              <dt>Receita em {{ c.segmento }}</dt>
              <dd class="mono">{{ a.resumo.posicaoSegmento }}º <span class="cotacao-ref">de {{ a.resumo.clientesSegmento }}</span></dd>
            </div>
          </dl>
          <p v-if="!a.resumo.receitaMensal && !c.contratos.length" class="cotacao-nota">
            Sem receita: a planilha não trouxe valor mensal e os serviços deste cliente ainda não têm preço.
            <RouterLink to="/precos" class="link-acao">Definir preços dos serviços</RouterLink> ou cadastre um contrato abaixo.
          </p>
          <p v-if="a.resumo.potencialMensal > 0 && !poucosPares" class="cotacao-nota">
            Fatia do faturamento: quanto do faturamento anual dele vira receita para nós. Potencial: quanto ele pagaria a mais
            por mês se a fatia fosse a mesma da mediana dos pares
            <template v-if="a.resumo.faturamentoEstimado">(faturamento estimado pela faixa da planilha)</template>.
          </p>
        </section>

        <!-- Atendimento: briefing da conversa e registro do que foi conversado -->
        <AtendimentoCliente :cliente-id="c.id" class="modulo m-atendimento" />

        <!-- Sinais -->
        <section class="modulo m-sinais" aria-labelledby="t-sinais">
          <header class="modulo-topo">
            <h2 id="t-sinais">Sinais</h2>
            <span class="mono text-kairos-muted">{{ c.insights.length }}</span>
          </header>
          <ol v-if="c.insights.length" class="sinais">
            <li v-for="i in c.insights" :key="i.id">
              <p class="sinal-tipo" :class="{ forte: critico(i.tipo) }">
                <span class="ponto" :class="{ sinal: critico(i.tipo) }" aria-hidden="true"></span>
                {{ TIPOS[i.tipo] ?? i.tipo }}
              </p>
              <p class="mt-1 text-sm text-pretty">{{ i.descricao }}</p>
            </li>
          </ol>
          <p v-else class="text-sm text-kairos-muted">Nenhum sinal para este cliente.</p>

          <div class="recalculo">
            <p class="text-sm text-kairos-muted" role="status">
              <template v-if="recalculando">Analisando a carteira…</template>
              <span v-else-if="recalculo.erro" class="text-kairos-blush">{{ recalculo.erro }}</span>
              <template v-else-if="recalculo.feito">Sinais atualizados agora.</template>
              <template v-else-if="c.ultimaAnalise">Última análise em {{ dia(c.ultimaAnalise) }}.</template>
              <template v-else>A análise ainda não rodou nesta carteira.</template>
            </p>
            <button type="button" class="botao-secundario" :disabled="recalculando" @click="recalcular">
              <LoaderCircle v-if="recalculando" class="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
              <RotateCw v-else class="size-4" aria-hidden="true" />
              Recalcular sinais
            </button>
          </div>
        </section>

        <!-- Posição no segmento -->
        <section class="modulo m-posicao" aria-labelledby="t-posicao">
          <header class="modulo-topo">
            <h2 id="t-posicao">Posição em {{ c.segmento }}</h2>
            <span class="mono text-kairos-muted">{{ c.posicao.clientes.length }} {{ c.posicao.clientes.length === 1 ? 'cliente' : 'clientes' }}</span>
          </header>

          <p v-if="c.faturamento == null && !c.faixaFaturamento" class="text-sm text-kairos-muted">
            Faturamento não informado. Edite o cliente para compará-lo com o segmento.
          </p>
          <template v-else-if="posicao">
            <p class="posicao-frase">
              <span :class="usaFaixa ? 'faixa-destaque' : 'mono'">{{ faturamentoTexto }}</span>
              <span v-if="posicao.comparacao" class="text-kairos-muted">, {{ posicao.comparacao }}</span>
            </p>

            <div
              class="faixa"
              role="img"
              :aria-label="`Faturamento dos ${c.posicao.clientes.length} clientes de ${c.segmento}, de ${posicao.minRotulo} a ${posicao.maxRotulo}. Mediana: ${posicao.medianaRotulo}. Este cliente: ${faturamentoTexto}.`"
            >
              <span class="eixo" aria-hidden="true"></span>
              <span v-if="posicao.medianaX != null" class="mediana" :style="{ left: `${posicao.medianaX}%` }" aria-hidden="true">
                <span class="mediana-rotulo" :class="{ esquerda: posicao.medianaX > 70 }">mediana <span :class="{ mono: !usaFaixa }">{{ posicao.medianaRotulo }}</span></span>
              </span>
              <span
                v-for="p in posicao.pontos"
                :key="p.id"
                class="ponto-faixa"
                :class="{ eu: p.eu }"
                :style="{ left: `${p.x}%` }"
                aria-hidden="true"
              ></span>
            </div>
            <div class="faixa-limites" :class="{ mono: !usaFaixa }" aria-hidden="true">
              <span>{{ posicao.minRotulo }}</span>
              <span>{{ posicao.maxRotulo }}</span>
            </div>
            <p v-if="posicao.poucos" class="mt-4 text-sm text-kairos-muted">
              Poucos clientes neste segmento: a comparação ainda diz pouco.
            </p>
          </template>
        </section>

        <!-- Evolução da receita: área no estilo terminal de preços -->
        <section v-if="a?.evolucao.length" class="modulo m-evolucao" aria-labelledby="t-evolucao">
          <header class="evolucao-topo">
            <div class="min-w-0">
              <h2 id="t-evolucao" class="text-base font-medium">Receita do cliente</h2>
              <p class="evolucao-cotacao" aria-live="polite">
                <span class="cotacao-valor">{{ moeda.format(pontoFoco.receita) }}</span>
                <span v-if="variacaoPeriodo !== null" class="variacao" :class="{ queda: variacaoPeriodo < 0 }">{{ variacaoFmt(variacaoPeriodo) }}</span>
                <span class="evolucao-mes">
                  {{ nomeMes(pontoFoco.mes) }}<template v-if="referenciaEvolucao.length && pontoFoco.medianaPares != null"> · pares {{ moeda.format(pontoFoco.medianaPares) }}</template>
                </span>
              </p>
            </div>
            <div v-if="a.evolucao.length > 2" class="alternador" role="radiogroup" aria-label="Período do gráfico">
              <button v-for="p in PERIODOS" :key="p.id" type="button" role="radio" :aria-checked="periodo === p.id" @click="periodo = p.id">
                {{ p.rotulo }}
              </button>
            </div>
          </header>
          <template v-if="evolucao.length > 1">
            <GraficoArea
              class="mt-4"
              :titulo="`Receita mensal de ${c.nome} mês a mês, comparada à mediana dos pares`"
              :pontos="pontosEvolucao"
              :referencia="referenciaEvolucao.length ? referenciaEvolucao : null"
              nome-referencia="Mediana dos pares"
              :formatar-valor="(v) => moeda.format(v)"
              :formatar-eixo="(v) => moedaCurta.format(v)"
              :altura="260"
              @foco="(i) => (foco = i)"
            />
            <p class="evolucao-legenda">
              <span><span class="traco" aria-hidden="true"></span>Receita do cliente</span>
              <span v-if="referenciaEvolucao.length"><span class="traco tracejado" aria-hidden="true"></span>Mediana dos pares ({{ a.pares.criterio }})</span>
              <span v-if="exemploAte">Até {{ nomeMes(exemploAte) }}, histórico de demonstração.</span>
            </p>
          </template>
          <p v-else class="mt-3 text-sm text-kairos-muted">
            O histórico deste cliente começa este mês. A curva aparece a partir do próximo mês.
          </p>
        </section>

        <!-- Comparação com os pares -->
        <section v-if="a" class="modulo m-pares" aria-labelledby="t-pares">
          <header class="modulo-topo">
            <h2 id="t-pares">Comparado aos pares</h2>
            <span class="mono text-kairos-muted">{{ a.pares.criterio }} · {{ a.pares.quantidade }}</span>
          </header>
          <p v-if="!a.pares.quantidade" class="text-sm text-kairos-muted">Nenhum outro cliente em {{ c.segmento }} para comparar.</p>
          <ul v-else class="reguas">
            <li v-for="m in a.pares.metricas" :key="m.nome">
              <div class="regua-topo">
                <span>{{ m.nome }}</span>
                <span><span class="mono">{{ valorMetrica(m, m.valor) }}</span> <span class="regua-posicao">{{ m.posicao }}º de {{ m.total }}</span></span>
              </div>
              <div
                class="regua"
                role="img"
                :aria-label="`${m.nome}: ${valorMetrica(m, m.valor)}, mediana dos pares ${valorMetrica(m, m.mediana)}, entre ${valorMetrica(m, m.minimo)} e ${valorMetrica(m, m.maximo)}`"
              >
                <span class="regua-cheia" :style="{ width: `${naRegua(m, m.valor)}%` }"></span>
                <span class="regua-mediana" :style="{ left: `${naRegua(m, m.mediana)}%` }"></span>
                <span class="regua-ponto" :style="{ left: `${naRegua(m, m.valor)}%` }"></span>
              </div>
              <div class="regua-base mono">
                <span>{{ valorMetrica(m, m.minimo) }}</span>
                <span>mediana {{ valorMetrica(m, m.mediana) }}</span>
                <span>{{ valorMetrica(m, m.maximo) }}</span>
              </div>
            </li>
          </ul>
          <p v-if="a.pares.quantidade && poucosPares" class="mt-4 text-sm text-kairos-muted">
            Só {{ a.pares.quantidade }} {{ a.pares.quantidade === 1 ? 'par' : 'pares' }} para comparar: a mediana ainda diz pouco.
          </p>
        </section>

        <!-- Serviços entre os pares: livro de ofertas -->
        <section v-if="a" class="modulo m-servicos" aria-labelledby="t-servicos">
          <header class="modulo-topo">
            <h2 id="t-servicos">Serviços entre os pares</h2>
            <span class="mono text-kairos-muted">% dos pares que contratam</span>
          </header>
          <p v-if="!a.servicos.length" class="text-sm text-kairos-muted">Nenhum serviço registrado entre os pares ainda.</p>
          <template v-else>
            <ol class="livro">
              <li v-for="s in a.servicos" :key="s.nome" :class="{ tem: s.clienteTem, fraco: !s.clienteTem && !ehOportunidade(s) }">
                <span class="livro-barra" :style="{ width: `${s.totalPares ? (s.paresComServico / s.totalPares) * 100 : 0}%` }" aria-hidden="true"></span>
                <span class="livro-nome">{{ s.nome }}</span>
                <span class="livro-pares mono">{{ s.paresComServico }} de {{ s.totalPares }}</span>
                <span class="livro-pct mono">{{ s.totalPares ? pctFmt(s.paresComServico / s.totalPares, 0) : '—' }}</span>
                <span class="livro-status">
                  <template v-if="s.clienteTem"><Check class="size-3.5" aria-hidden="true" /> contrata</template>
                  <template v-else-if="ehOportunidade(s)"><Plus class="size-3.5" aria-hidden="true" /> oferecer</template>
                  <template v-else>não tem</template>
                </span>
              </li>
            </ol>
            <p class="mt-3 text-[0.8rem] text-kairos-muted">
              Primeiro o que os pares mais contratam e este cliente ainda não. “Oferecer” aparece quando metade ou mais dos pares contrata.
            </p>
          </template>
        </section>

        <!-- Contratos -->
        <section class="modulo m-contratos" aria-labelledby="t-contratos">
          <header class="modulo-topo">
            <h2 id="t-contratos">Contratos <span class="mono ml-1 font-normal text-kairos-muted">{{ c.contratos.length }}</span></h2>
            <button v-if="!criandoContrato" type="button" class="botao-secundario" @click="abrirNovoContrato">
              <Plus class="size-4" aria-hidden="true" /> Novo contrato
            </button>
          </header>

          <form v-if="criandoContrato" class="form-linha" novalidate @submit.prevent="salvarContrato" @keydown.esc="criandoContrato = false">
            <div>
              <label class="rotulo" for="nc-valor">Valor (R$)</label>
              <input id="nc-valor" ref="campoValor" v-model="formContrato.valor" type="number" min="0" step="0.01" inputmode="decimal" class="campo mono" />
            </div>
            <div>
              <label class="rotulo" for="nc-data">Início</label>
              <input id="nc-data" v-model="formContrato.dataInicio" type="date" class="campo mono" />
            </div>
            <div>
              <label class="rotulo" for="nc-status">Status</label>
              <select id="nc-status" v-model="formContrato.status" class="campo">
                <option v-for="s in STATUS" :key="s.codigo" :value="s.codigo">{{ s.nome }}</option>
              </select>
            </div>
            <div class="form-acoes">
              <button type="submit" class="botao-primario" :disabled="salvandoContrato">{{ salvandoContrato ? 'Criando…' : 'Criar contrato' }}</button>
              <button type="button" class="botao-secundario" @click="criandoContrato = false">Cancelar</button>
            </div>
            <p v-if="formContrato.erro" role="alert" class="erro-campo col-span-full">{{ formContrato.erro }}</p>
          </form>

          <p v-if="!c.contratos.length && !criandoContrato" class="text-sm text-kairos-muted">
            Nenhum contrato ainda.
            <button type="button" class="link-acao ml-1" @click="abrirNovoContrato">Criar o primeiro contrato</button>
          </p>

          <ul class="contratos">
            <li v-for="ct in c.contratos" :key="ct.id" class="contrato">
              <div class="contrato-linha">
                <label class="contrato-status">
                  <span class="sr-only">Status do contrato de {{ moeda.format(ct.valor) }}</span>
                  <select class="campo" :value="ct.status" :disabled="statusSalvando === ct.id || !!ct.origem" @change="mudarStatus(ct, $event)">
                    <option v-for="s in STATUS" :key="s.codigo" :value="s.codigo">{{ s.nome }}</option>
                  </select>
                </label>
                <p class="mono contrato-valor">
                  {{ moeda.format(ct.valor) }}
                  <span v-if="ct.origem" class="contrato-origem">{{ ct.origem === 'planilha' ? 'da planilha' : 'estimado pelos serviços' }}</span>
                </p>
                <p class="text-sm text-kairos-muted">desde <span class="mono">{{ dia(ct.dataInicio) }}</span></p>
                <p class="text-sm text-kairos-muted contrato-qtd">
                  {{ ct.servicos.length }} {{ ct.servicos.length === 1 ? 'serviço' : 'serviços' }}
                </p>
                <button
                  v-if="auth.podeEditar && !ct.origem"
                  type="button"
                  class="botao-icone"
                  :disabled="excluindo === `contrato-${ct.id}`"
                  :aria-label="`Excluir contrato de ${moeda.format(ct.valor)}`"
                  title="Excluir contrato"
                  @click="excluirContrato(ct)"
                >
                  <Trash2 class="size-4" aria-hidden="true" />
                </button>
              </div>
              <p v-if="erroStatus[ct.id]" role="alert" class="erro-campo">{{ erroStatus[ct.id] }}</p>
              <p v-for="s in sinaisDoContrato(ct.id)" :key="s.id" class="contrato-sinal" :class="{ forte: critico(s.tipo) }">
                <span class="ponto" :class="{ sinal: critico(s.tipo) }" aria-hidden="true"></span>{{ s.descricao }}
              </p>

              <ul v-if="ct.servicos.length" class="servicos">
                <li v-for="sv in ct.servicos" :key="sv.id">
                  <span class="text-kairos-muted">{{ sv.categoria }}</span>
                  <span>{{ sv.nome }}</span>
                  <span v-if="sv.descricao" class="text-kairos-muted servico-desc">{{ sv.descricao }}</span>
                  <button
                    v-if="auth.podeEditar"
                    type="button"
                    class="botao-icone pequeno"
                    :disabled="excluindo === `servico-${sv.id}`"
                    :aria-label="`Remover serviço ${sv.nome}`"
                    title="Remover serviço"
                    @click="excluirServico(sv)"
                  >
                    <X class="size-3.5" aria-hidden="true" />
                  </button>
                </li>
              </ul>

              <form
                v-if="servicoAberto === ct.id"
                class="form-linha mt-3"
                novalidate
                @submit.prevent="salvarServico(ct.id)"
                @keydown.esc="servicoAberto = null"
              >
                <div>
                  <label class="rotulo" :for="`servico-categoria-${ct.id}`">Categoria</label>
                  <input :id="`servico-categoria-${ct.id}`" v-model="formServico.categoria" class="campo" list="categorias" />
                </div>
                <div>
                  <label class="rotulo" :for="`servico-nome-${ct.id}`">Serviço</label>
                  <input :id="`servico-nome-${ct.id}`" v-model="formServico.nome" class="campo" />
                </div>
                <div>
                  <label class="rotulo" :for="`servico-desc-${ct.id}`">Descrição (opcional)</label>
                  <input :id="`servico-desc-${ct.id}`" v-model="formServico.descricao" class="campo" />
                </div>
                <div class="form-acoes">
                  <button type="submit" class="botao-primario" :disabled="salvandoServico">{{ salvandoServico ? 'Salvando…' : 'Adicionar' }}</button>
                  <button type="button" class="botao-secundario" @click="servicoAberto = null">Cancelar</button>
                </div>
                <p v-if="formServico.erro" role="alert" class="erro-campo col-span-full">{{ formServico.erro }}</p>
              </form>
              <p v-else-if="ct.origem" class="mt-2 text-[0.8rem] text-kairos-muted">
                Criado pelo Kairós a partir da planilha: muda sozinho a cada envio
                <template v-if="ct.origem === 'estimado'">ou quando os <RouterLink to="/precos" class="link-acao">preços dos serviços</RouterLink> mudam</template>.
              </p>
              <button v-else type="button" class="link-acao mt-3" @click="abrirServico(ct.id)">
                <Plus class="size-4" aria-hidden="true" /> Adicionar serviço
              </button>
            </li>
          </ul>
          <datalist id="categorias">
            <option v-for="cat in CATEGORIAS" :key="cat" :value="cat"></option>
          </datalist>
        </section>
      </div>
    </main>
  </div>
</template>

<style scoped>
.detalhe {
  font-variant-numeric: tabular-nums;
}
.mono {
  font-family: var(--font-mono);
  font-size: 0.85rem;
}
.voltar {
  display: inline-flex;
  align-items: center;
  gap: 0.4rem;
  min-height: 2.5rem;
  font-size: 0.875rem;
  color: var(--muted);
  transition: color 0.2s var(--ease-out);
}
.voltar:hover {
  color: var(--white);
}
.vazio {
  padding: clamp(2rem, 6vw, 4rem);
  border: 1px solid var(--line);
  border-radius: 0.7rem;
  background: var(--black-soft);
}

/* Mesma placa do Painel: módulos separados por linhas de 1px. */
.placa {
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
.m-topo,
.m-resumo,
.m-atendimento,
.m-evolucao,
.m-contratos { grid-column: span 12; }
.m-sinais,
.m-pares { grid-column: span 5; }
.m-posicao,
.m-servicos { grid-column: span 7; }

/* ---------- Resumo: faixa de cotação (estilo terminal de preços) ---------- */
.m-resumo {
  padding-block: 1.1rem;
}
.cotacao {
  display: grid;
  grid-template-columns: minmax(14rem, 1.4fr) repeat(4, minmax(0, 1fr));
}
.cotacao > div {
  min-width: 0;
  padding-inline: 1.25rem;
  border-left: 1px solid var(--line);
}
.cotacao > div:first-child {
  padding-left: 0;
  border-left: 0;
}
.cotacao dt {
  font-size: 0.78rem;
  color: var(--muted);
}
.cotacao dd {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 0.25rem 0.5rem;
  margin-top: 0.35rem;
  font-size: 1rem;
}
.cotacao-valor {
  font-family: var(--font-mono);
  font-size: clamp(1.5rem, 2.6vw, 1.9rem);
  line-height: 1;
  letter-spacing: -0.03em;
  color: var(--white);
}
.cotacao-ref {
  font-size: 0.8rem;
  color: var(--muted);
}
.origem-link {
  text-decoration: underline;
  text-decoration-color: var(--line);
  text-underline-offset: 3px;
}
.origem-link:hover {
  color: var(--white);
}
.contrato-origem {
  margin-left: 0.5rem;
  padding: 0.1rem 0.4rem;
  border: 1px solid var(--line);
  border-radius: 0.25rem;
  font-family: var(--font-sans);
  font-size: 0.72rem;
  color: var(--muted);
  white-space: nowrap;
}
.cotacao-nota {
  margin-top: 0.9rem;
  max-width: 80ch;
  font-size: 0.8rem;
  color: var(--muted);
}
/* Variação: alta em branco, queda em rosa (o sinal de risco do Kairos). */
.variacao {
  display: inline-flex;
  align-items: baseline;
  gap: 0.3rem;
  padding: 0.12rem 0.4rem;
  border-radius: 0.25rem;
  background: rgba(244, 242, 237, 0.08);
  font-family: var(--font-mono);
  font-size: 0.8rem;
  color: var(--white);
}
.variacao.queda {
  background: rgba(254, 200, 200, 0.12);
  color: var(--blush);
}
.variacao-prazo {
  font-size: 0.7rem;
  opacity: 0.7;
}
@media (max-width: 68.6875em) {
  .cotacao {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    row-gap: 1rem;
  }
  .cotacao-principal {
    grid-column: 1 / -1;
  }
  .cotacao > div {
    padding-inline: 0;
    border-left: 0;
  }
  .cotacao > div:nth-child(n + 2) {
    padding-top: 0.9rem;
    border-top: 1px solid var(--line);
  }
}

/* ---------- Evolução da receita ---------- */
.evolucao-topo {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 0.75rem 1rem;
}
.evolucao-cotacao {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 0.25rem 0.75rem;
  margin-top: 0.5rem;
}
.evolucao-mes {
  font-family: var(--font-mono);
  font-size: 0.8rem;
  color: var(--muted);
}
.evolucao-legenda {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem 1.25rem;
  margin-top: 0.75rem;
  font-size: 0.8rem;
  color: var(--muted);
}
.evolucao-legenda > span {
  display: inline-flex;
  align-items: center;
  gap: 0.45rem;
}
.traco {
  display: inline-block;
  width: 1.1rem;
  border-top: 1.5px solid var(--white);
}
.traco.tracejado {
  border-top: 1px dashed rgba(244, 242, 237, 0.55);
}
.alternador {
  display: inline-flex;
  padding: 2px;
  border: 1px solid var(--line);
  border-radius: 0.25rem;
}
.alternador button {
  min-width: 2.75rem;
  min-height: 2rem;
  padding-inline: 0.6rem;
  border-radius: 0.25rem;
  font-family: var(--font-mono);
  font-size: 0.8rem;
  color: var(--muted);
  transition: background-color 0.2s var(--ease-out), color 0.2s var(--ease-out);
}
.alternador button:hover {
  color: var(--white);
}
.alternador button[aria-checked='true'] {
  background: rgba(244, 242, 237, 0.1);
  color: var(--white);
}
.alternador button:focus-visible {
  outline: 2px solid var(--white);
  outline-offset: 2px;
}

/* ---------- Comparado aos pares: réguas (como a faixa mínima-máxima de um ativo) ---------- */
.reguas {
  display: grid;
  gap: 1.4rem;
}
.regua-topo {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 0.25rem 1rem;
  font-size: 0.875rem;
}
.regua-posicao {
  margin-left: 0.35rem;
  font-family: var(--font-mono);
  font-size: 0.75rem;
  color: var(--muted);
}
.regua {
  position: relative;
  height: 0.375rem;
  margin-top: 0.7rem;
  border-radius: 999px;
  background: rgba(244, 242, 237, 0.1);
}
.regua-cheia {
  position: absolute;
  inset: 0 auto 0 0;
  border-radius: 999px;
  background: linear-gradient(90deg, rgba(244, 242, 237, 0.08), rgba(244, 242, 237, 0.5));
}
.regua-mediana {
  position: absolute;
  top: -0.3rem;
  bottom: -0.3rem;
  width: 1px;
  background: var(--muted);
}
.regua-ponto {
  position: absolute;
  top: 50%;
  width: 0.8rem;
  height: 0.8rem;
  border: 2px solid var(--black-soft);
  border-radius: 50%;
  background: var(--white);
  transform: translate(-50%, -50%);
}
.regua-base {
  display: flex;
  justify-content: space-between;
  gap: 0.5rem;
  margin-top: 0.5rem;
  font-size: 0.72rem;
  color: var(--muted);
}

/* ---------- Serviços entre os pares: livro de ofertas ---------- */
.livro {
  display: grid;
  gap: 2px;
}
.livro li {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto 3.25rem 6.5rem;
  align-items: center;
  gap: 0.75rem;
  min-height: 2.5rem;
  padding-inline: 0.75rem;
  overflow: hidden;
  border-radius: 0.25rem;
  font-size: 0.875rem;
}
/* A barra de fundo cresce da direita, como a profundidade num livro de ofertas. */
.livro-barra {
  position: absolute;
  inset: 0 0 0 auto;
  background: rgba(244, 242, 237, 0.09);
  transition: width 0.4s var(--ease-out);
}
.livro li.tem .livro-barra {
  background: rgba(244, 242, 237, 0.04);
}
.livro li > :not(.livro-barra) {
  position: relative;
}
.livro-nome {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.livro-pares,
.livro-pct {
  font-size: 0.78rem;
  text-align: right;
  color: var(--muted);
}
.livro-pct {
  color: var(--white);
}
.livro-status {
  display: inline-flex;
  align-items: center;
  justify-content: flex-end;
  gap: 0.3rem;
  font-size: 0.8rem;
  color: var(--white);
}
.livro li.tem .livro-nome,
.livro li.tem .livro-pct,
.livro li.tem .livro-status,
.livro li.fraco .livro-nome,
.livro li.fraco .livro-pct,
.livro li.fraco .livro-status {
  color: var(--muted);
}
.livro li.fraco .livro-barra {
  background: rgba(244, 242, 237, 0.04);
}
@media (max-width: 37.4375em) {
  .livro li {
    grid-template-columns: minmax(0, 1fr) 3rem 5.5rem;
  }
  .livro-pares {
    display: none;
  }
  /* No celular o nome quebra em duas linhas em vez de virar "Firewall geren…". */
  .livro li {
    padding-block: 0.35rem;
  }
  .livro-nome {
    white-space: normal;
    line-height: 1.3;
  }
}
@media (prefers-reduced-motion: reduce) {
  .livro-barra {
    transition: none;
  }
}
@media (max-width: 56.1875em) {
  .placa > .modulo { grid-column: span 12; }
  .modulo { padding: 1.25rem; }
}
.modulo-topo {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem 1rem;
  margin-bottom: 1.25rem;
}
.modulo-topo h2 {
  font-size: 1rem;
  font-weight: 500;
}

.meta {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem 2rem;
}
.meta dt {
  font-size: 0.85rem;
  color: var(--muted);
}
.meta dd {
  margin-top: 0.15rem;
  font-size: 0.875rem;
}

.edicao-campos {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 1rem;
}
@media (max-width: 56.1875em) {
  .edicao-campos {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 37.4375em) {
  .edicao-campos {
    grid-template-columns: 1fr;
  }
  .edicao-campos .col-span-2 {
    grid-column: auto;
  }
}

/* Sinais */
.sinais {
  display: grid;
}
.sinais li {
  padding-block: 0.85rem;
  border-top: 1px solid var(--line);
}
.sinais li:first-child {
  padding-top: 0;
  border-top: 0;
}
.sinal-tipo {
  display: inline-flex;
  align-items: center;
  gap: 0.45rem;
  font-size: 0.85rem;
  color: var(--muted);
}
.sinal-tipo.forte {
  color: var(--blush);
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
.recalculo {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem 1rem;
  margin-top: auto;
  padding-top: 1.25rem;
}

/* Posição no segmento */
.posicao-frase {
  font-size: 1rem;
}
.posicao-frase .mono {
  font-size: 1.3rem;
  letter-spacing: -0.02em;
}
.faixa {
  position: relative;
  height: 4.5rem;
  margin-top: 1.5rem;
}
.eixo {
  position: absolute;
  inset: auto 0 1.25rem;
  height: 1px;
  background: var(--line);
}
.mediana {
  position: absolute;
  bottom: 0.5rem;
  width: 1px;
  height: 3.25rem;
  background: rgba(244, 242, 237, 0.45);
}
.mediana-rotulo {
  position: absolute;
  top: -0.2rem;
  left: 0.4rem;
  font-size: 0.75rem;
  color: var(--muted);
  white-space: nowrap;
}
.mediana-rotulo .mono {
  font-size: 0.75rem;
  color: var(--white);
}
/* Mediana perto da borda direita: o rótulo vai para a esquerda da linha para não sair do módulo. */
.mediana-rotulo.esquerda {
  right: 0.4rem;
  left: auto;
}
.ponto-faixa {
  position: absolute;
  bottom: calc(1.25rem - 0.3rem);
  width: 0.6rem;
  height: 0.6rem;
  margin-left: -0.3rem;
  border-radius: 50%;
  background: rgba(244, 242, 237, 0.35);
}
.ponto-faixa.eu {
  bottom: calc(1.25rem - 0.5rem);
  width: 1rem;
  height: 1rem;
  margin-left: -0.5rem;
  background: var(--white);
  box-shadow: 0 0 0 4px var(--black-soft);
}
.servicos-planilha ul {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem;
}
.servicos-planilha li {
  padding: 0.2rem 0.65rem;
  border: 1px solid var(--line);
  border-radius: 999px;
  font-size: 0.85rem;
}
.faixa-destaque {
  font-size: 1.3rem;
  letter-spacing: -0.02em;
}
.faixa-limites {
  display: flex;
  justify-content: space-between;
  margin-top: 0.25rem;
  font-size: 0.85rem;
  color: var(--muted);
}

/* Contratos */
.contratos {
  display: grid;
}
.contrato {
  padding-block: 1rem;
  border-top: 1px solid var(--line);
}
.contrato:first-child {
  border-top: 0;
  padding-top: 0;
}
.form-linha + .contratos .contrato:first-child {
  margin-top: 1.25rem;
  padding-top: 1rem;
  border-top: 1px solid var(--line);
}
.contrato-linha {
  display: grid;
  grid-template-columns: 9rem 9rem minmax(0, 1fr) auto auto;
  align-items: center;
  gap: 0.5rem 1.25rem;
}
.contrato-valor {
  font-size: 1rem;
}
@media (max-width: 37.4375em) {
  .contrato-linha {
    grid-template-columns: 1fr auto;
  }
  .contrato-qtd {
    text-align: right;
  }
  .contrato-linha .botao-icone {
    grid-column: 2;
    justify-self: end;
  }
}
.contrato-sinal {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  margin-top: 0.6rem;
  font-size: 0.875rem;
  color: var(--muted);
}
.contrato-sinal.forte {
  color: var(--blush);
}
.servicos {
  display: grid;
  gap: 0.35rem;
  margin-top: 0.75rem;
  padding-left: 1rem;
  border-left: 1px solid var(--line);
  font-size: 0.875rem;
}
.servicos li {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.25rem 0.75rem;
}
/* Botão só com ícone (excluir contrato / remover serviço). 2.5rem = alvo de toque confortável. */
.botao-icone {
  display: inline-grid;
  place-items: center;
  width: 2.5rem;
  height: 2.5rem;
  border-radius: 0.25rem;
  color: var(--muted);
  transition: color 0.15s var(--ease-out), background-color 0.15s var(--ease-out);
}
.botao-icone.pequeno {
  width: 2rem;
  height: 2rem;
}
.botao-icone:hover:not(:disabled) {
  color: var(--blush);
  background: rgba(255, 255, 255, 0.04);
}
.botao-icone:focus-visible {
  outline: 2px solid var(--white);
  outline-offset: -2px;
}
.botao-icone:disabled {
  opacity: 0.4;
}
.form-linha {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 12rem)) auto;
  align-items: end;
  gap: 0.75rem;
  padding: 1rem;
  border: 1px solid var(--line);
  border-radius: 0.25rem;
  background: rgba(255, 255, 255, 0.015);
}
.form-acoes {
  display: flex;
  gap: 0.5rem;
}
@media (max-width: 56.1875em) {
  .form-linha {
    grid-template-columns: 1fr 1fr;
  }
  .form-acoes {
    grid-column: 1 / -1;
  }
}
@media (max-width: 37.4375em) {
  .form-linha {
    grid-template-columns: 1fr;
  }
}

.esq {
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
  .esq {
    animation: none;
  }
}
</style>
