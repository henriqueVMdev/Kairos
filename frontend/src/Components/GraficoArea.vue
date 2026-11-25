<script setup>
// Gráfico de área no estilo de terminal de mercado (OKX), nas cores do Kairos:
//   - linha fina branca com gradiente embaixo, eixo de valores à DIREITA;
//   - etiqueta com o último valor encostada no eixo e linha pontilhada até ela;
//   - cursor em cruz: linhas no ponto apontado e etiquetas do mês (embaixo) e do valor (à direita).
// Não tem caixa de tooltip: quem mostra o ponto apontado é a tela, pelo evento "foco"
// (o cabeçalho troca para o mês apontado, como num terminal de preços).
//
// Uso: <GraficoArea :pontos="[{ mes: '2026-11', valor: 1200 }]" :referencia="[{ mes, valor }]" @foco="..." />
import { computed } from 'vue'
import { Line } from 'vue-chartjs'
import { base, tema, transparente } from '../lib/chart.js'
import { nomeMes } from '../lib/series.js'

const props = defineProps({
  titulo: { type: String, required: true },
  pontos: { type: Array, required: true }, // [{ mes, valor }]
  referencia: { type: Array, default: null }, // [{ mes, valor }] linha tracejada de comparação
  nomeReferencia: { type: String, default: 'Referência' },
  altura: { type: Number, default: 260 },
  formatarValor: { type: Function, required: true },
  formatarEixo: { type: Function, required: true },
})
const emit = defineEmits(['foco']) // índice do ponto apontado, ou null ao sair

const t = tema()

const dados = computed(() => {
  const datasets = [{
    label: 'valor',
    data: props.pontos.map((p) => p.valor),
    borderColor: t.branco,
    borderWidth: 1.5,
    pointRadius: 0,
    pointHoverRadius: 4,
    pointHoverBackgroundColor: t.branco,
    pointHoverBorderColor: t.painel,
    pointHoverBorderWidth: 2,
    tension: 0.25,
    fill: 'start',
    // Gradiente vertical: claro junto da linha, sumindo até o eixo. Criado na hora do desenho,
    // porque precisa da altura real da área do gráfico (chartArea).
    backgroundColor: (contexto) => {
      const { ctx, chartArea } = contexto.chart
      if (!chartArea) return 'transparent'
      const g = ctx.createLinearGradient(0, chartArea.top, 0, chartArea.bottom)
      g.addColorStop(0, transparente(t.branco, 0.22))
      g.addColorStop(1, transparente(t.branco, 0))
      return g
    },
  }]
  if (props.referencia) {
    const porMes = new Map(props.referencia.map((p) => [p.mes, p.valor]))
    datasets.push({
      label: 'referencia',
      data: props.pontos.map((p) => porMes.get(p.mes) ?? null),
      borderColor: transparente(t.branco, 0.4),
      borderDash: [4, 4],
      borderWidth: 1,
      pointRadius: 0,
      pointHoverRadius: 3,
      pointHoverBackgroundColor: transparente(t.branco, 0.6),
      tension: 0.25,
      fill: false,
      spanGaps: true,
    })
  }
  return { labels: props.pontos.map((p) => nomeMes(p.mes)), datasets }
})

// Etiqueta em forma de pílula (fundo claro, texto escuro) encostada num eixo.
function etiqueta(ctx, texto, x, y, alinhar) {
  ctx.font = `11px ${t.mono}`
  const largura = ctx.measureText(texto).width + 12
  const altura = 18
  const esquerda = alinhar === 'centro' ? x - largura / 2 : x
  ctx.fillStyle = t.branco
  ctx.beginPath()
  ctx.roundRect(esquerda, y - altura / 2, largura, altura, 3)
  ctx.fill()
  ctx.fillStyle = t.painel
  ctx.textBaseline = 'middle'
  ctx.textAlign = 'left'
  ctx.fillText(texto, esquerda + 6, y + 0.5)
}

const terminal = {
  id: 'terminal',
  afterDatasetsDraw(chart) {
    const { ctx, chartArea, scales } = chart
    const linha = chart.getDatasetMeta(0).data
    if (!linha.length) return
    const ativo = chart.getActiveElements().find((e) => e.datasetIndex === 0)
    ctx.save()
    ctx.setLineDash([3, 3])
    ctx.lineWidth = 1
    if (ativo) {
      // Cursor em cruz no ponto apontado.
      const { x, y } = linha[ativo.index]
      ctx.strokeStyle = transparente(t.branco, 0.35)
      ctx.beginPath()
      ctx.moveTo(x, chartArea.top)
      ctx.lineTo(x, chartArea.bottom)
      ctx.moveTo(chartArea.left, y)
      ctx.lineTo(chartArea.right, y)
      ctx.stroke()
      ctx.setLineDash([])
      etiqueta(ctx, props.formatarEixo(props.pontos[ativo.index].valor), chartArea.right + 4, y)
      etiqueta(ctx, chart.data.labels[ativo.index], x, chartArea.bottom + 12, 'centro')
    } else {
      // Sem cursor: linha pontilhada e etiqueta no último valor (o "preço" atual).
      const ultimo = linha.at(-1)
      ctx.strokeStyle = transparente(t.branco, 0.25)
      ctx.beginPath()
      ctx.moveTo(chartArea.left, ultimo.y)
      ctx.lineTo(chartArea.right, ultimo.y)
      ctx.stroke()
      ctx.setLineDash([])
      etiqueta(ctx, props.formatarEixo(props.pontos.at(-1).valor), chartArea.right + 4, ultimo.y)
    }
    ctx.restore()
  },
  // Saiu do gráfico: avisa a tela para voltar o cabeçalho ao último mês.
  afterEvent(chart, { event }) {
    if (event.type === 'mouseout') emit('foco', null)
  },
}

// Limites do eixo calculados aqui: 8% de folga acima e abaixo dos dados (o gráfico "aproxima" da curva,
// como num terminal de preços), mas nunca abaixo de zero, porque receita e contagens não são negativas.
const limites = computed(() => {
  const valores = [...props.pontos.map((p) => p.valor), ...(props.referencia ?? []).map((p) => p.valor)]
  const menor = Math.min(...valores)
  const maior = Math.max(...valores)
  const folga = (maior - menor) * 0.08 || Math.abs(maior) * 0.1 || 1
  return { min: Math.max(0, menor - folga), max: maior + folga }
})

const opcoes = computed(() => {
  const b = base(t)
  return {
    ...b,
    layout: { padding: { right: 4, bottom: 4 } },
    interaction: { mode: 'index', intersect: false },
    onHover: (_e, elementos) => {
      const ponto = elementos.find((e) => e.datasetIndex === 0)
      emit('foco', ponto ? ponto.index : null)
    },
    scales: {
      x: {
        grid: { display: false },
        border: { color: t.linha },
        ticks: { color: t.apagado, font: { family: t.mono, size: 11 }, maxRotation: 0, autoSkipPadding: 22 },
      },
      y: {
        position: 'right',
        min: limites.value.min,
        max: limites.value.max,
        grid: { color: transparente(t.branco, 0.06) },
        border: { display: false },
        ticks: { color: t.apagado, font: { family: t.mono, size: 11 }, maxTicksLimit: 5, padding: 8,
          callback: (v) => props.formatarEixo(v) },
      },
    },
    plugins: { ...b.plugins, legend: { display: false }, tooltip: { enabled: false } },
  }
})
</script>

<template>
  <!-- O vue-chartjs já desenha o <canvas role="img">; o título vai nele (aria-label). -->
  <div class="relative" :style="{ height: `${altura}px` }">
    <Line :data="dados" :options="opcoes" :aria-label="titulo" :plugins="[terminal]" />
  </div>
</template>
