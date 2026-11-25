<script setup>
// Próximos 6 meses da tela de Cenários:
//   - histórico recente (linha cheia branca);
//   - "sem mudanças": a previsão do sistema (tracejada apagada);
//   - "com o cenário": previsão + efeito das premissas entrando aos poucos (rosa, atualiza na hora);
//   - leque do Monte Carlo (opcional): área onde caem 80% das simulações e a mediana (rosa pontilhado);
//   - meta (opcional): linha horizontal.
import { computed } from 'vue'
import { Line } from 'vue-chartjs'
import { base, tema, transparente } from '../lib/chart.js'
import { nomeMes } from '../lib/series.js'

const props = defineProps({
  titulo: { type: String, required: true },
  historico: { type: Array, required: true }, // [{ mes, valor }]
  meses: { type: Array, required: true }, // os 6 meses previstos ["2026-12", ...]
  semMudancas: { type: Array, required: true }, // 6 valores
  comCenario: { type: Array, required: true }, // 6 valores
  leque: { type: Object, default: null }, // { p10: [], p50: [], p90: [] } do Monte Carlo
  meta: { type: Number, default: null },
  altura: { type: Number, default: 280 },
  formatarValor: { type: Function, required: true },
  formatarEixo: { type: Function, required: true },
})

const t = tema()

const dados = computed(() => {
  const ultimo = props.historico.at(-1)
  const n = props.historico.length
  const vazio = Array(n - 1).fill(null)
  // As linhas do futuro começam no último ponto real, para saírem de onde o histórico termina.
  const futuro = (valores) => [...vazio, ultimo.valor, ...valores]
  const labels = [...props.historico.map((p) => p.mes), ...props.meses].map(nomeMes)
  const datasets = [
    { label: 'Histórico', data: [...props.historico.map((p) => p.valor), ...Array(props.meses.length).fill(null)],
      borderColor: t.branco, backgroundColor: t.branco, borderWidth: 2, pointRadius: 0, pointHoverRadius: 4, tension: 0 },
    { label: 'Sem mudanças (previsão)', data: futuro(props.semMudancas),
      borderColor: transparente(t.branco, 0.5), backgroundColor: transparente(t.branco, 0.5), borderDash: [6, 4],
      borderWidth: 1.5, pointRadius: 0, pointHoverRadius: 3, tension: 0 },
    { label: 'Com o cenário', data: futuro(props.comCenario),
      borderColor: t.rosa, backgroundColor: t.rosa, borderWidth: 2, pointRadius: 0, pointHoverRadius: 4, tension: 0 },
  ]
  if (props.leque) {
    // Faixa: "_p90" preenche até o dataset seguinte ("_p10").
    datasets.push(
      { label: '_p90', data: futuro(props.leque.p90), borderWidth: 0, pointRadius: 0, backgroundColor: transparente(t.rosa, 0.14), fill: '+1', tension: 0 },
      { label: '_p10', data: futuro(props.leque.p10), borderWidth: 0, pointRadius: 0, fill: false, tension: 0 },
      { label: 'Mediana das simulações', data: futuro(props.leque.p50), borderColor: t.rosa, backgroundColor: t.rosa,
        borderDash: [2, 3], borderWidth: 1.5, pointRadius: 0, pointHoverRadius: 3, tension: 0, faixa: props.leque },
    )
  }
  if (props.meta) {
    datasets.push({ label: 'Meta', data: labels.map(() => props.meta), borderColor: transparente(t.rosa, 0.7),
      backgroundColor: transparente(t.rosa, 0.7), borderDash: [8, 4], borderWidth: 1, pointRadius: 0, pointHoverRadius: 0 })
  }
  return { labels, datasets }
})

const opcoes = computed(() => {
  const b = base(t)
  const n = props.historico.length
  return {
    ...b,
    interaction: { mode: 'index', intersect: false },
    scales: {
      x: { grid: { display: false }, border: { color: t.linha },
        ticks: { color: t.apagado, font: { family: t.mono, size: 11 }, maxRotation: 0, autoSkipPadding: 18 } },
      y: { grid: { color: t.linha }, border: { display: false },
        ticks: { color: t.apagado, font: { family: t.mono, size: 11 }, callback: (v) => props.formatarEixo(v), maxTicksLimit: 5 } },
    },
    plugins: {
      ...b.plugins,
      legend: { ...b.plugins.legend, labels: { ...b.plugins.legend.labels, filter: (item) => !item.text.startsWith('_') } },
      tooltip: {
        ...b.plugins.tooltip,
        filter: (item) => !item.dataset.label.startsWith('_') && item.raw != null && item.dataset.label !== 'Meta',
        callbacks: {
          label: (ctx) => ` ${ctx.dataset.label}: ${props.formatarValor(ctx.raw)}`,
          afterLabel: (ctx) => {
            const i = ctx.dataIndex - n // posição no futuro (0 = primeiro mês previsto)
            const faixa = ctx.dataset.faixa
            return faixa && i >= 0 ? `   80% das simulações entre ${props.formatarValor(faixa.p10[i])} e ${props.formatarValor(faixa.p90[i])}` : ''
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
    <Line :data="dados" :options="opcoes" :aria-label="titulo" />
  </div>
</template>
