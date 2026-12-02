<script setup>
// Gráfico XY em SVG puro (sem biblioteca): colunas (vertical) ou barras (horizontal),
// uma série ou várias empilhadas. Eixos, linhas de grade, rótulos, legenda e tooltip.
//
// Uso:
//   <GraficoXY titulo="Clientes por faixa" :categorias="['Até 360 mil', ...]"
//              :series="[{ nome: 'Clientes', valores: [6, 8, 2], cor: '#bab8b4' }]" />
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

const props = defineProps({
  titulo: { type: String, required: true }, // nome acessível do gráfico
  categorias: { type: Array, required: true }, // eixo das categorias (X nas colunas, Y nas barras)
  series: { type: Array, required: true }, // [{ nome, valores: number[], cor }]
  horizontal: { type: Boolean, default: false },
  altura: { type: Number, default: 240 },
  formatarValor: { type: Function, default: (v) => new Intl.NumberFormat('pt-BR').format(v) },
  formatarEixo: { type: Function, default: null }, // padrão: o mesmo de formatarValor
  inteiros: { type: Boolean, default: true }, // contagens: marcas do eixo só em números inteiros
})

// ---------- largura real (o SVG é desenhado em pixels, para o texto não esticar) ----------
const caixa = ref(null)
const largura = ref(600)
let observador
onMounted(() => {
  observador = new ResizeObserver(([e]) => (largura.value = Math.max(240, Math.round(e.contentRect.width))))
  observador.observe(caixa.value)
})
onBeforeUnmount(() => observador?.disconnect())

const empilhado = computed(() => props.series.length > 1)
const totais = computed(() => props.categorias.map((_, i) => props.series.reduce((s, se) => s + (se.valores[i] || 0), 0)))
const formatarEixo = computed(() => props.formatarEixo ?? props.formatarValor)

// ---------- escala: "números redondos" no eixo (0, 5, 10, 15...) ----------
const escala = computed(() => {
  const maximo = Math.max(0, ...totais.value)
  const bruto = maximo / 4 || 1
  const potencia = 10 ** Math.floor(Math.log10(bruto))
  const fator = bruto / potencia
  let passo = (fator <= 1 ? 1 : fator <= 2 ? 2 : fator <= 5 ? 5 : 10) * potencia
  if (props.inteiros) passo = Math.max(1, Math.round(passo))
  const topo = Math.max(passo, Math.ceil(maximo / passo) * passo)
  const marcas = []
  for (let v = 0; v <= topo + 1e-9; v += passo) marcas.push(v)
  return { topo, marcas }
})

// ---------- margens: espaço para os textos dos eixos ----------
const CHAR = 6.6 // largura aproximada de um caractere a 12px
const margem = computed(() => {
  if (props.horizontal) {
    const maiorRotulo = Math.max(...props.categorias.map((c) => String(c).length), 4)
    return { top: 8, right: 56, bottom: 26, left: Math.min(170, maiorRotulo * CHAR + 12) }
  }
  const maiorMarca = Math.max(...escala.value.marcas.map((m) => formatarEixo.value(m).length))
  return { top: 22, right: 8, bottom: 40, left: maiorMarca * CHAR + 14 }
})
const area = computed(() => ({
  w: largura.value - margem.value.left - margem.value.right,
  h: props.altura - margem.value.top - margem.value.bottom,
}))

// Faixa de cada categoria e espessura da barra: no máximo 24px, o resto é respiro.
const faixa = computed(() => (props.horizontal ? area.value.h : area.value.w) / Math.max(1, props.categorias.length))
const espessura = computed(() => Math.min(24, faixa.value * 0.6))
const posValor = (v) => (v / escala.value.topo) * (props.horizontal ? area.value.w : area.value.h)

// Retângulo com 4px de canto arredondado só na ponta do dado (a base fica reta).
function caminho(x, y, w, h, arredondar) {
  const r = arredondar ? Math.min(4, props.horizontal ? w : h, (props.horizontal ? h : w) / 2) : 0
  if (w <= 0 || h <= 0) return ''
  if (props.horizontal) {
    return `M${x},${y} H${x + w - r} Q${x + w},${y} ${x + w},${y + r} V${y + h - r} Q${x + w},${y + h} ${x + w - r},${y + h} H${x} Z`
  }
  return `M${x},${y + h} V${y + r} Q${x},${y} ${x + r},${y} H${x + w - r} Q${x + w},${y} ${x + w},${y + r} V${y + h} Z`
}

// Segmentos de cada categoria (empilhados de baixo para cima / da esquerda para a direita),
// com 2px de espaço entre um segmento e outro.
const barras = computed(() =>
  props.categorias.map((cat, i) => {
    const centro = (i + 0.5) * faixa.value
    let acumulado = 0
    const visiveis = props.series.map((s, j) => ({ s, j, v: s.valores[i] || 0 })).filter((x) => x.v > 0)
    const segmentos = visiveis.map(({ s, j, v }, k) => {
      const inicio = posValor(acumulado)
      acumulado += v
      const fim = posValor(acumulado)
      const tamanho = Math.max(0, fim - inicio - (k < visiveis.length - 1 ? 2 : 0))
      const ultimo = k === visiveis.length - 1
      const d = props.horizontal
        ? caminho(inicio, centro - espessura.value / 2, tamanho, espessura.value, ultimo)
        : caminho(centro - espessura.value / 2, area.value.h - inicio - tamanho, espessura.value, tamanho, ultimo)
      return { d, cor: s.cor, chave: j }
    })
    return { cat, i, centro, total: totais.value[i], segmentos, fim: posValor(totais.value[i]) }
  })
)

// Rótulo da categoria quebrado em até 2 linhas para caber na faixa (colunas).
function linhas(texto) {
  if (props.horizontal) return [String(texto)]
  const cabe = Math.max(4, Math.floor(faixa.value / CHAR))
  const palavras = String(texto).split(' ')
  const resultado = ['']
  for (const p of palavras) {
    const atual = resultado[resultado.length - 1]
    if (!atual) resultado[resultado.length - 1] = p
    else if ((atual + ' ' + p).length <= cabe) resultado[resultado.length - 1] = atual + ' ' + p
    else if (resultado.length < 2) resultado.push(p)
    else resultado[1] = resultado[1] + ' ' + p
  }
  return resultado.map((l) => (l.length > cabe + 2 ? l.slice(0, cabe) + '…' : l))
}

// Largura de um texto do eixo, medida com a fonte de verdade (CHAR é só uma estimativa para as margens).
let pincel
function larguraTexto(texto) {
  pincel ??= document.createElement('canvas').getContext('2d')
  if (!pincel) return String(texto).length * CHAR
  pincel.font = `12px ${getComputedStyle(document.documentElement).getPropertyValue('--font-sans') || 'sans-serif'}`
  return pincel.measureText(String(texto)).width
}

// Com muitas categorias numa tela estreita (12 meses no celular), os rótulos não cabem lado a lado e viram
// uma linha só de texto. Aí mostra um rótulo a cada "salto" categorias, contando a partir da última
// (o mês mais recente sempre aparece). As barras continuam todas; o tooltip diz qual é qual.
const saltoRotulo = computed(() => {
  if (props.horizontal || !props.categorias.length) return 1
  const maior = Math.max(...props.categorias.flatMap((c) => linhas(c).map(larguraTexto)))
  return Math.max(1, Math.ceil((maior + 6) / faixa.value))
})
const mostrarRotulo = (i) => (props.categorias.length - 1 - i) % saltoRotulo.value === 0

// ---------- tooltip: a faixa inteira da categoria é a área de toque (maior que a barra) ----------
const ativa = ref(null)
const tooltip = computed(() => {
  if (ativa.value == null) return null
  const b = barras.value[ativa.value]
  const x = props.horizontal ? margem.value.left + b.fim + 10 : margem.value.left + b.centro
  const y = props.horizontal ? margem.value.top + b.centro : margem.value.top + area.value.h - b.fim - 8
  return {
    titulo: b.cat,
    linhas: props.series.map((s) => ({ nome: s.nome, cor: s.cor, valor: props.formatarValor(s.valores[b.i] || 0) })),
    total: empilhado.value ? props.formatarValor(b.total) : null,
    estilo: {
      left: `${Math.min(Math.max(x, 70), largura.value - 70)}px`,
      top: `${y}px`,
      transform: props.horizontal ? 'translate(0, -50%)' : 'translate(-50%, -100%)',
    },
  }
})
const rotuloAcessivel = (b) =>
  `${b.cat}: ` + props.series.map((s) => `${s.nome} ${props.formatarValor(s.valores[b.i] || 0)}`).join(', ')
</script>

<template>
  <figure class="grafico" :aria-label="titulo">
    <!-- Legenda: só com 2 séries ou mais (uma série já é nomeada pelo título do bloco). -->
    <ul v-if="empilhado" class="legenda">
      <li v-for="s in series" :key="s.nome">
        <span class="amostra" :style="{ background: s.cor }" aria-hidden="true"></span>
        {{ s.nome }}
        <span class="mono">{{ formatarValor(s.valores.reduce((a, b) => a + (b || 0), 0)) }}</span>
      </li>
    </ul>

    <div ref="caixa" class="caixa" @pointerleave="ativa = null">
      <svg :width="largura" :height="altura" :viewBox="`0 0 ${largura} ${altura}`" role="group" :aria-label="titulo">
        <g :transform="`translate(${margem.left},${margem.top})`">
          <!-- grade + marcas do eixo de valores -->
          <g v-for="m in escala.marcas" :key="m" class="grade">
            <template v-if="!horizontal">
              <line :x1="0" :x2="area.w" :y1="area.h - posValor(m)" :y2="area.h - posValor(m)" />
              <text :x="-10" :y="area.h - posValor(m)" dy="0.32em" text-anchor="end">{{ formatarEixo(m) }}</text>
            </template>
            <template v-else>
              <line :x1="posValor(m)" :x2="posValor(m)" :y1="0" :y2="area.h" />
              <text :x="posValor(m)" :y="area.h + 18" text-anchor="middle">{{ formatarEixo(m) }}</text>
            </template>
          </g>

          <g v-for="b in barras" :key="b.cat">
            <!-- área de toque da categoria: a faixa inteira, focável pelo teclado -->
            <rect
              v-if="!horizontal"
              class="alvo"
              :class="{ ativo: ativa === b.i }"
              :x="b.centro - faixa / 2"
              :y="0"
              :width="faixa"
              :height="area.h"
              tabindex="0"
              role="img"
              :aria-label="rotuloAcessivel(b)"
              @pointerenter="ativa = b.i"
              @focus="ativa = b.i"
              @blur="ativa = null"
            />
            <rect
              v-else
              class="alvo"
              :class="{ ativo: ativa === b.i }"
              :x="-margem.left"
              :y="b.centro - faixa / 2"
              :width="area.w + margem.left"
              :height="faixa"
              tabindex="0"
              role="img"
              :aria-label="rotuloAcessivel(b)"
              @pointerenter="ativa = b.i"
              @focus="ativa = b.i"
              @blur="ativa = null"
            />

            <path v-for="seg in b.segmentos" :key="seg.chave" :d="seg.d" :fill="seg.cor" class="barra" :class="{ horizontal }" />

            <!-- valor na ponta (total, quando empilhado) -->
            <text
              v-if="b.total > 0"
              class="valor"
              :x="horizontal ? b.fim + 8 : b.centro"
              :y="horizontal ? b.centro : area.h - b.fim - 7"
              :dy="horizontal ? '0.32em' : 0"
              :text-anchor="horizontal ? 'start' : 'middle'"
            >{{ formatarValor(b.total) }}</text>

            <!-- rótulo da categoria -->
            <text
              v-if="!horizontal && mostrarRotulo(b.i)"
              class="categoria"
              :x="b.centro"
              :y="area.h + 16"
              text-anchor="middle"
            ><tspan v-for="(l, k) in linhas(b.cat)" :key="k" :x="b.centro" :dy="k === 0 ? 0 : 14">{{ l }}</tspan></text>
            <text v-else-if="horizontal" class="categoria" :x="-12" :y="b.centro" dy="0.32em" text-anchor="end">{{ b.cat }}</text>
          </g>

          <!-- linha de base -->
          <line v-if="!horizontal" class="base" :x1="0" :x2="area.w" :y1="area.h" :y2="area.h" />
          <line v-else class="base" :x1="0" :x2="0" :y1="0" :y2="area.h" />
        </g>
      </svg>

      <div v-if="tooltip" class="tooltip" :style="tooltip.estilo" aria-hidden="true">
        <p class="tooltip-titulo">{{ tooltip.titulo }}</p>
        <p v-for="l in tooltip.linhas" :key="l.nome" class="tooltip-linha">
          <span class="chave" :style="{ background: l.cor }"></span>
          <strong>{{ l.valor }}</strong> <span>{{ l.nome }}</span>
        </p>
        <p v-if="tooltip.total" class="tooltip-linha"><strong>{{ tooltip.total }}</strong> <span>no total</span></p>
      </div>
    </div>

    <!-- A mesma informação em tabela, para leitores de tela.
         O sr-only fica num div: numa <table>, a largura de 1px é ignorada e a tabela invisível
         alargava a página no celular (rolagem lateral no Painel). -->
    <div class="sr-only">
    <table>
      <caption>{{ titulo }}</caption>
      <thead>
        <tr>
          <th scope="col">Categoria</th>
          <th v-for="s in series" :key="s.nome" scope="col">{{ s.nome }}</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(cat, i) in categorias" :key="cat">
          <th scope="row">{{ cat }}</th>
          <td v-for="s in series" :key="s.nome">{{ formatarValor(s.valores[i] || 0) }}</td>
        </tr>
      </tbody>
    </table>
    </div>
  </figure>
</template>

<style scoped>
.grafico {
  margin: 0;
  font-variant-numeric: tabular-nums;
}
.caixa {
  position: relative;
  width: 100%;
}
svg {
  display: block;
  overflow: visible;
}
.grade line {
  stroke: var(--line);
  stroke-width: 1;
}
.grade text,
.categoria {
  fill: var(--muted);
  font-size: 12px;
}
.grade text {
  font-family: var(--font-mono);
  font-size: 11px;
}
.base {
  stroke: rgba(244, 242, 237, 0.35);
  stroke-width: 1;
}
.valor {
  fill: var(--white);
  font-family: var(--font-mono);
  font-size: 11px;
}
.alvo {
  fill: transparent;
  outline: none;
  cursor: default;
}
.alvo.ativo {
  fill: rgba(255, 255, 255, 0.035);
}
.alvo:focus-visible {
  stroke: var(--white);
  stroke-width: 1.5;
}
.barra {
  pointer-events: none;
  transform-box: fill-box;
  transform-origin: bottom;
  animation: crescer-y 0.6s var(--ease-out) both;
}
.barra.horizontal {
  transform-origin: left;
  animation-name: crescer-x;
}
@keyframes crescer-y {
  from {
    transform: scaleY(0);
  }
}
@keyframes crescer-x {
  from {
    transform: scaleX(0);
  }
}

.legenda {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem 1.1rem;
  margin-bottom: 0.75rem;
  font-size: 0.85rem;
  color: var(--muted);
}
.legenda li {
  display: inline-flex;
  align-items: center;
  gap: 0.4rem;
}
.amostra {
  width: 0.7rem;
  height: 0.7rem;
  border-radius: 0.25rem;
}
.mono {
  font-family: var(--font-mono);
  color: var(--white);
}

.tooltip {
  position: absolute;
  z-index: 5;
  min-width: 9rem;
  padding: 0.55rem 0.7rem;
  border: 1px solid var(--line);
  border-radius: 0.25rem;
  background: var(--panel);
  box-shadow: 0 6px 18px rgba(0, 0, 0, 0.45);
  font-size: 0.8rem;
  pointer-events: none;
  white-space: nowrap;
}
.tooltip-titulo {
  margin-bottom: 0.3rem;
  color: var(--muted);
}
.tooltip-linha {
  display: flex;
  align-items: center;
  gap: 0.45rem;
}
.tooltip-linha strong {
  font-family: var(--font-mono);
  font-weight: 400;
  color: var(--white);
}
.tooltip-linha span:not(.chave) {
  color: var(--muted);
}
.chave {
  display: inline-block;
  width: 0.7rem;
  height: 2px;
  border-radius: 100px;
}

@media (prefers-reduced-motion: reduce) {
  .barra {
    animation: none;
  }
}
</style>
