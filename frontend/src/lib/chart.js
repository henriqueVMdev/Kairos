// Chart.js "sob medida": registra só as peças que os gráficos do Kairós usam.
// Registrar só o necessário deixa o arquivo final menor (o resto da biblioteca nem entra no build).
import {
  Chart,
  CategoryScale,
  Filler,
  LinearScale,
  LineController,
  LineElement,
  LogarithmicScale,
  PointElement,
  ScatterController,
  Tooltip,
  Legend,
} from 'chart.js'

Chart.register(CategoryScale, LinearScale, LogarithmicScale, LineController, ScatterController,
  LineElement, PointElement, Filler, Tooltip, Legend)

// Cores e fontes vêm dos tokens do style.css, para os gráficos seguirem o tema do app.
export function tema() {
  const css = getComputedStyle(document.documentElement)
  const v = (nome, padrao) => css.getPropertyValue(nome).trim() || padrao
  return {
    branco: v('--white', '#f4f2ed'),
    rosa: v('--blush', '#fec8c8'),
    apagado: v('--muted', '#9a9995'),
    linha: v('--line', 'rgba(255,255,255,0.14)'),
    painel: v('--panel', '#101010'),
    fonte: v('--font-sans', 'Manrope, sans-serif'),
    mono: v('--font-mono', 'DM Mono, monospace'),
  }
}

// "#f4f2ed" + 0.3 -> "rgba(244, 242, 237, 0.3)". Aceita cor já em rgba (devolve como está).
export function transparente(cor, alfa) {
  if (!cor.startsWith('#')) return cor
  const n = parseInt(cor.slice(1), 16)
  return `rgba(${(n >> 16) & 255}, ${(n >> 8) & 255}, ${n & 255}, ${alfa})`
}

// Opções de tooltip e eixos iguais em todos os gráficos.
export function base(t) {
  return {
    responsive: true,
    maintainAspectRatio: false, // a altura vem do container
    animation: { duration: 300 },
    font: { family: t.fonte },
    plugins: {
      tooltip: {
        backgroundColor: t.painel,
        borderColor: t.linha,
        borderWidth: 1,
        titleColor: t.branco,
        bodyColor: t.branco,
        footerColor: t.apagado,
        titleFont: { family: t.fonte, weight: '600' },
        bodyFont: { family: t.mono, size: 12 },
        footerFont: { family: t.fonte, size: 11, weight: '400' },
        padding: 10,
        boxPadding: 4,
      },
      legend: {
        position: 'bottom',
        align: 'start',
        labels: { color: t.apagado, font: { family: t.fonte, size: 12 }, boxWidth: 18, boxHeight: 2, padding: 14 },
      },
    },
  }
}
