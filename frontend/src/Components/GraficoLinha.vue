<script setup>
// Gráfico de linha no tempo: histórico (linha cheia), previsão principal (tracejada), faixa de
// incerteza de 80% (área sombreada) e, com "comparar", as previsões dos outros métodos (pontilhadas).
//
// Uso:
//   <GraficoLinha titulo="Receita mensal" :linhas="[{ nome: 'Receita', historico, metodos }]" :comparar="false" />
// historico e metodos vêm de montarSerie (src/lib/series.js).
import { computed } from 'vue'
import { Line } from 'vue-chartjs'
import { base, tema, transparente } from '../lib/chart.js'
import { mesesDoGrafico, nomeMes } from '../lib/series.js'

const props = defineProps({
  titulo: { type: String, required: true }, // descrição para leitor de tela
  linhas: { type: Array, required: true }, // [{ nome, historico, metodos }]
  comparar: { type: Boolean, default: false },
  altura: { type: Number, default: 260 },
  formatarValor: { type: Function, default: (v) => new Intl.NumberFormat('pt-BR').format(v) },
  formatarEixo: { type: Function, default: null },
})

const t = tema()
// Uma cor por linha, no tom do app: branco, rosa e versões mais apagadas dos dois.
const CORES = [t.branco, t.rosa, transparente(t.branco, 0.55), transparente(t.rosa, 0.55), transparente(t.branco, 0.32)]

const meses = computed(() => mesesDoGrafico(props.linhas))
const ultimoReal = computed(() => {
  const finais = props.linhas.map((l) => l.historico.at(-1)?.mes).filter(Boolean).sort()
  return finais.at(-1)
})

// Coloca os pontos de uma lista [{ mes, valor }] nas posições do eixo X (null onde não há ponto).
function alinhar(pontos, campo = 'valor') {
  const porMes = new Map(pontos.map((p) => [p.mes, p[campo]]))
  return meses.value.map((m) => (porMes.has(m) ? porMes.get(m) : null))
}

const dados = computed(() => {
  const datasets = []
  const unica = props.linhas.length === 1
  props.linhas.forEach((linha, i) => {
    const cor = CORES[i % CORES.length]
    const ultimo = linha.historico.at(-1)
    // A previsão começa no último ponto real, para a linha tracejada sair de onde a cheia termina.
    const comecoDa = (pontos, campo) => [{ mes: ultimo.mes, valor: ultimo.valor, inferior: ultimo.valor, superior: ultimo.valor }, ...pontos]
      .map((p) => ({ mes: p.mes, valor: p[campo] }))
    const nomeLinha = unica ? 'Histórico' : linha.nome

    datasets.push({
      label: nomeLinha, data: alinhar(linha.historico), borderColor: cor, backgroundColor: cor,
      borderWidth: 2, pointRadius: 0, pointHoverRadius: 4, tension: 0,
    })

    const [principal, ...outros] = linha.metodos
    if (!principal || !ultimo) return
    // Faixa de incerteza: "superior" preenche até o dataset seguinte ("inferior"). Só com uma linha,
    // para várias faixas sobrepostas não virarem uma mancha.
    if (unica) {
      datasets.push({
        label: '_faixa_sup', data: alinhar(comecoDa(principal.pontos, 'superior')), borderWidth: 0, pointRadius: 0,
        backgroundColor: transparente(cor.startsWith('#') ? cor : t.branco, 0.1), fill: '+1', tension: 0,
      })
      datasets.push({ label: '_faixa_inf', data: alinhar(comecoDa(principal.pontos, 'inferior')), borderWidth: 0, pointRadius: 0, fill: false, tension: 0 })
    }
    datasets.push({
      label: unica ? `Previsão: ${principal.nome}` : `${linha.nome} (previsão)`,
      data: alinhar(comecoDa(principal.pontos, 'valor')),
      borderColor: cor, backgroundColor: cor, borderDash: [6, 4], borderWidth: 2, pointRadius: 0, pointHoverRadius: 4, tension: 0,
      faixa: unica ? principal.pontos : null, erro: principal.erro,
    })
    if (props.comparar) {
      for (const m of outros) {
        datasets.push({
          label: `${m.nome}${m.erro != null ? ` (erro ${m.erro.toLocaleString('pt-BR')}%)` : ''}`,
          data: alinhar(comecoDa(m.pontos, 'valor')),
          borderColor: transparente(t.branco, 0.45), backgroundColor: transparente(t.branco, 0.45),
          borderDash: [2, 3], borderWidth: 1.5, pointRadius: 0, pointHoverRadius: 3, tension: 0,
        })
      }
    }
  })
  return { labels: meses.value.map(nomeMes), datasets }
})

// Linha vertical tracejada onde o histórico acaba e a previsão começa. O texto é "previsão →", e não
// "hoje": em novos contratos o último mês do histórico é o anterior (o mês atual ainda não fechou).
const marcaHoje = {
  id: 'marcaHoje',
  afterDatasetsDraw(chart) {
    const i = meses.value.indexOf(ultimoReal.value)
    if (i < 0 || i === meses.value.length - 1) return
    const x = chart.scales.x.getPixelForValue(i)
    const { top, bottom } = chart.chartArea
    const ctx = chart.ctx
    ctx.save()
    ctx.strokeStyle = t.linha
    ctx.setLineDash([3, 3])
    ctx.beginPath()
    ctx.moveTo(x, top)
    ctx.lineTo(x, bottom)
    ctx.stroke()
    ctx.fillStyle = t.apagado
    ctx.font = `11px ${t.fonte}`
    // No celular a previsão ocupa pouco espaço à direita: se o texto não cabe ali, vai para a esquerda
    // da linha, e a seta continua apontando para a área da previsão.
    const texto = 'previsão →'
    const cabeADireita = x + 4 + ctx.measureText(texto).width <= chart.chartArea.right
    ctx.textAlign = cabeADireita ? 'left' : 'right'
    ctx.fillText(texto, cabeADireita ? x + 4 : x - 4, top + 10)
    ctx.restore()
  },
}

const opcoes = computed(() => {
  const b = base(t)
  const eixo = props.formatarEixo ?? props.formatarValor
  return {
    ...b,
    interaction: { mode: 'index', intersect: false },
    scales: {
      x: {
        grid: { display: false },
        border: { color: t.linha },
        ticks: { color: t.apagado, font: { family: t.mono, size: 11 }, maxRotation: 0, autoSkipPadding: 18 },
      },
      y: {
        beginAtZero: false,
        grid: { color: t.linha },
        border: { display: false },
        ticks: { color: t.apagado, font: { family: t.mono, size: 11 }, callback: (v) => eixo(v), maxTicksLimit: 5 },
      },
    },
    plugins: {
      ...b.plugins,
      legend: { ...b.plugins.legend, labels: { ...b.plugins.legend.labels, filter: (item) => !item.text.startsWith('_') } },
      tooltip: {
        ...b.plugins.tooltip,
        filter: (item) => !item.dataset.label.startsWith('_') && item.raw != null,
        callbacks: {
          label: (ctx) => ` ${ctx.dataset.label}: ${props.formatarValor(ctx.raw)}`,
          // Na previsão principal, mostra também a faixa de 80%.
          afterLabel: (ctx) => {
            const faixa = ctx.dataset.faixa?.find((p) => nomeMes(p.mes) === ctx.label)
            return faixa ? `   80% de chance entre ${props.formatarValor(faixa.inferior)} e ${props.formatarValor(faixa.superior)}` : ''
          },
        },
      },
    },
  }
})
</script>

<template>
  <!-- O vue-chartjs já desenha o <canvas role="img">; o título vai nele (aria-label). -->
  <div class="relative" :style="{ height: `${altura}px` }">
    <Line :data="dados" :options="opcoes" :aria-label="titulo" :plugins="[marcaHoje]" />
  </div>
</template>
