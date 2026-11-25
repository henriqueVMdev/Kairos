<script setup>
// Gráfico de dispersão "Potencial × receita": cada ponto é um cliente.
//   eixo X = faturamento do cliente (o tamanho do negócio dele), em escala logarítmica,
//            porque vai de centenas de mil a dezenas de milhões;
//   eixo Y = receita mensal que ele gera para nós (contratos ativos).
// A área destacada (direita, embaixo) são clientes grandes que contratam pouco: a lista de oportunidades.
// Clicar num ponto emite "abrir" com o id do cliente.
import { computed } from 'vue'
import { Scatter } from 'vue-chartjs'
import { base, tema, transparente } from '../lib/chart.js'

const props = defineProps({
  titulo: { type: String, required: true },
  pontos: { type: Array, required: true }, // [{ id, nome, x, y, nivel }]
  corteX: { type: Number, default: null }, // a partir daqui, "fatura muito"
  corteY: { type: Number, default: null }, // abaixo daqui, "contrata pouco"
  altura: { type: Number, default: 320 },
  formatarX: { type: Function, required: true },
  formatarY: { type: Function, required: true },
})
const emit = defineEmits(['abrir'])

const t = tema()
// Cada nível com cor E forma diferentes (quem não distingue cores ainda separa pela forma):
// A = círculo branco cheio, B = círculo rosa cheio, C = anel vazado.
const NIVEIS = [
  { nivel: 'A', nome: 'Nível A', fundo: t.branco, borda: t.branco },
  { nivel: 'B', nome: 'Nível B', fundo: t.rosa, borda: t.rosa },
  { nivel: 'C', nome: 'Nível C', fundo: 'transparent', borda: t.branco },
]

// Muitos clientes têm a mesma faixa de faturamento (a planilha traz faixas, não valores), e ficariam
// empilhados no mesmo ponto. Um deslocamento pequeno e sempre igual para o mesmo cliente (±8%,
// calculado pelo id) separa os pontos sem mudar a leitura.
const espalhar = (p) => p.x * (1 + (((p.id * 37) % 17) - 8) / 100)

const dados = computed(() => ({
  datasets: NIVEIS.map(({ nivel, nome, fundo, borda }) => ({
    label: nome,
    data: props.pontos.filter((p) => p.nivel === nivel).map((p) => ({ x: espalhar(p), y: p.y, cliente: p })),
    backgroundColor: fundo,
    borderColor: borda,
    borderWidth: 1.5,
    pointRadius: 5,
    pointHoverRadius: 7,
  })),
}))

// Pinta de rosa bem claro a área de oportunidade antes de desenhar os pontos.
const areaOportunidade = {
  id: 'areaOportunidade',
  beforeDatasetsDraw(chart) {
    if (props.corteX == null || props.corteY == null) return
    const { x, y } = chart.scales
    const { right, bottom } = chart.chartArea
    const esquerda = Math.max(x.getPixelForValue(props.corteX), chart.chartArea.left)
    const topo = Math.max(y.getPixelForValue(props.corteY), chart.chartArea.top)
    const ctx = chart.ctx
    ctx.save()
    ctx.fillStyle = transparente(t.rosa, 0.08)
    ctx.fillRect(esquerda, topo, right - esquerda, bottom - topo)
    // O rótulo só cabe quando a área tem largura (no celular ela fica estreita e o texto cobriria os pontos).
    if (right - esquerda > 170) {
      ctx.fillStyle = t.rosa
      ctx.font = `11px ${t.fonte}`
      ctx.textAlign = 'right'
      ctx.fillText('grandes que contratam pouco', right - 6, topo + 14)
    }
    ctx.restore()
  },
}

const opcoes = computed(() => {
  const b = base(t)
  return {
    ...b,
    scales: {
      x: {
        type: 'logarithmic',
        grid: { color: t.linha },
        border: { display: false },
        title: { display: true, text: 'Faturamento do cliente', color: t.apagado, font: { family: t.fonte, size: 12 } },
        ticks: { color: t.apagado, font: { family: t.mono, size: 11 }, maxTicksLimit: 6, callback: (v) => props.formatarX(v) },
      },
      y: {
        beginAtZero: true,
        grid: { color: t.linha },
        border: { display: false },
        title: { display: true, text: 'Receita mensal para nós', color: t.apagado, font: { family: t.fonte, size: 12 } },
        ticks: { color: t.apagado, font: { family: t.mono, size: 11 }, maxTicksLimit: 5, callback: (v) => props.formatarY(v) },
      },
    },
    onClick: (_evento, elementos, chart) => {
      const e = elementos[0]
      if (e) emit('abrir', chart.data.datasets[e.datasetIndex].data[e.index].cliente.id)
    },
    onHover: (evento, elementos) => {
      evento.native.target.style.cursor = elementos.length ? 'pointer' : 'default'
    },
    plugins: {
      ...b.plugins,
      // Legenda com o próprio ponto (a padrão desenha um traço, que serve para linhas).
      legend: { ...b.plugins.legend, labels: { ...b.plugins.legend.labels, usePointStyle: true, pointStyle: 'circle', boxWidth: 8, boxHeight: 8 } },
      tooltip: {
        ...b.plugins.tooltip,
        callbacks: {
          title: (itens) => itens[0].raw.cliente.nome,
          label: (ctx) => {
            const c = ctx.raw.cliente
            return [` Nível ${c.nivel}`, ` Faturamento: ${props.formatarX(c.x)}`, ` Receita mensal: ${props.formatarY(c.y)}`]
          },
          footer: () => 'Clique para abrir a ficha',
        },
      },
    },
  }
})
</script>

<template>
  <!-- O vue-chartjs já desenha o <canvas role="img">; o título vai nele (aria-label). -->
  <div class="relative" :style="{ height: `${altura}px` }">
    <Scatter :data="dados" :options="opcoes" :aria-label="titulo" :plugins="[areaOportunidade]" />
  </div>
</template>
