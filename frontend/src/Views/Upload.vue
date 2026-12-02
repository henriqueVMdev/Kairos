<script setup>
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { FileSpreadsheet, Download, Wand2, Trash2, ChevronLeft, ChevronRight, Send, ArrowRight } from 'lucide-vue-next'
import { useUploadStore, TIPOS_ERRO, COLUNAS_ESPERADAS, TITULOS, linhaDaPlanilha } from '../Stores/uploadStore.js'
import FileUploadCard from '../Components/FileUploadCard.vue'
import AppHeader from '../Components/AppHeader.vue'

const store = useUploadStore()

// Títulos curtos para o cabeçalho da tabela (os completos ficam em TITULOS, na store).
const ROTULOS = {
  consultor: 'Consultor',
  codigo_cliente: 'Código',
  segmento: 'Segmento',
  nivel: 'Nível',
  faixa_faturamento: 'Faixa de faturamento',
  servicos: 'Serviços',
  nome: 'Nome',
  email: 'E-mail',
  telefone: 'Telefone'
}
// Larguras fixas: editar ou corrigir uma célula não pode deslocar as colunas.
const LARGURAS = { consultor: 11, codigo_cliente: 7, segmento: 9, nivel: 5, faixa_faturamento: 12, servicos: 16, nome: 14, email: 15, telefone: 9 }
const largura = (coluna) => `${LARGURAS[coluna] ?? 10}rem`
const larguraTabela = computed(() => `${store.colunas.reduce((soma, c) => soma + (LARGURAS[c] ?? 10), 4.5 + 3.5)}rem`)
const rotulo = (campo) => ROTULOS[campo] ?? campo
const POR_PAGINA = 25

const aba = ref('planilha')
const tipoFiltro = ref('')
const soComErro = ref(true)
const pagina = ref(0)
const celulaAtiva = ref(null) // { indice, campo }
const editando = ref(null) // { indice, campo }
const rascunho = ref('')
// Linhas corrigidas continuam visíveis no filtro, para o consultor ver o erro sumir.
const corrigidas = ref(new Set())

const temDados = computed(() => store.dadosTratados.length > 0)
const formatoTamanho = (bytes) => (bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))} KB` : `${(bytes / 1024 / 1024).toFixed(1)} MB`)

function errosDaCelula(indice, campo) {
  return (store.errosPorLinha.get(linhaDaPlanilha(indice)) ?? []).filter((e) => e.campo === campo)
}
const linhaTemErro = (indice) => store.errosPorLinha.has(linhaDaPlanilha(indice))

const filtrando = computed(() => store.totalErros > 0 && (soComErro.value || tipoFiltro.value))

const linhasVisiveis = computed(() => {
  const indices = store.dadosTratados.map((_, i) => i)
  if (!filtrando.value) return indices
  return indices.filter((i) => {
    if (corrigidas.value.has(i)) return true
    const erros = store.errosPorLinha.get(linhaDaPlanilha(i)) ?? []
    return tipoFiltro.value ? erros.some((e) => e.tipo === tipoFiltro.value) : erros.length > 0
  })
})

const totalPaginas = computed(() => Math.max(1, Math.ceil(linhasVisiveis.value.length / POR_PAGINA)))
const linhasDaPagina = computed(() => linhasVisiveis.value.slice(pagina.value * POR_PAGINA, (pagina.value + 1) * POR_PAGINA))

const errosListados = computed(() =>
  store.errosDadosPlanilha.filter((e) => !tipoFiltro.value || e.tipo === tipoFiltro.value)
)

const inspecao = computed(() => {
  if (!celulaAtiva.value) return null
  const { indice, campo } = celulaAtiva.value
  if (indice >= store.dadosTratados.length) return null
  return {
    endereco: `L${linhaDaPlanilha(indice)}`,
    campo: rotulo(campo),
    valor: String(store.dadosTratados[indice][campo] ?? '').trim(),
    erros: errosDaCelula(indice, campo)
  }
})

watch([tipoFiltro, soComErro], () => {
  pagina.value = 0
  corrigidas.value = new Set()
})
watch(totalPaginas, (n) => {
  if (pagina.value >= n) pagina.value = n - 1
})
watch(
  () => store.arquivo,
  () => {
    tipoFiltro.value = ''
    soComErro.value = true
    pagina.value = 0
    aba.value = 'planilha'
    celulaAtiva.value = null
    editando.value = null
    corrigidas.value = new Set()
  }
)

// Planilha restaurada do navegador (F5): os erros não são salvos, então valida de novo.
onMounted(() => {
  if (store.dadosTratados.length && !store.validado) store.validarDados()
  store.carregarHistorico()
})

// Histórico de envios: as 10 primeiras linhas, com opção de ver todas.
const HISTORICO_INICIAL = 10
const historicoCompleto = ref(false)
const historicoVisivel = computed(() =>
  historicoCompleto.value ? store.historico ?? [] : (store.historico ?? []).slice(0, HISTORICO_INICIAL)
)
const dataHora = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit' })
const formatarDataHora = (iso) => (iso ? dataHora.format(new Date(iso)).replace(',', '') : '—')

function escolherArquivo(files) {
  store.lerArquivo(files[0])
}

async function usarExemplo() {
  const resposta = await fetch('/exemplo-carteira.csv')
  const texto = await resposta.text()
  store.lerArquivo(new File([texto], 'exemplo-carteira.csv', { type: 'text/csv' }))
}

// Planilha de exemplo completa, sem erros: 16 clientes com nome, contato e valor mensal, que geram sinais no painel.
// É um .xlsx (binário), então vem como Blob e não como texto.
async function usarExemploCompleto() {
  const resposta = await fetch('/exemplo-carteira-completa.xlsx')
  const arquivo = await resposta.blob()
  store.lerArquivo(new File([arquivo], 'exemplo-carteira-completa.xlsx', {
    type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  }))
}

function focarCelula(indice, campo) {
  nextTick(() => document.querySelector(`[data-celula="${indice}:${campo}"]`)?.focus())
}

function editar(indice, campo) {
  editando.value = { indice, campo }
  rascunho.value = String(store.dadosTratados[indice][campo] ?? '')
}

function confirmar() {
  if (!editando.value) return
  const { indice, campo } = editando.value
  editando.value = null
  if (rascunho.value !== String(store.dadosTratados[indice][campo] ?? '')) {
    if (filtrando.value) corrigidas.value = new Set(corrigidas.value).add(indice)
    store.editarCelula(indice, campo, rascunho.value)
  }
  focarCelula(indice, campo)
}

function cancelar() {
  if (!editando.value) return
  const { indice, campo } = editando.value
  editando.value = null
  focarCelula(indice, campo)
}

function aoTeclar(e, indice, campo) {
  if (e.target !== e.currentTarget) return // teclas do editor não reabrem a edição
  if (e.key === 'Enter' || e.key === 'F2') {
    e.preventDefault()
    editar(indice, campo)
  }
}

function removerLinha(indice) {
  corrigidas.value = new Set()
  celulaAtiva.value = null
  store.removerLinha(indice)
}

function corrigirTudo() {
  if (filtrando.value) {
    const marcadas = new Set(corrigidas.value)
    for (const e of store.errosDadosPlanilha) if (e.corrigivel) marcadas.add(e.linha - 2)
    corrigidas.value = marcadas
  }
  store.corrigirAutomaticamente()
}

function irPara(erro) {
  const indice = erro.linha - 2
  aba.value = 'planilha'
  const posicao = linhasVisiveis.value.indexOf(indice)
  if (posicao === -1) {
    tipoFiltro.value = ''
    soComErro.value = false
  }
  nextTick(() => {
    pagina.value = Math.floor(linhasVisiveis.value.indexOf(indice) / POR_PAGINA)
    celulaAtiva.value = { indice, campo: erro.campo }
    focarCelula(indice, erro.campo)
  })
}

// Ao abrir a edição, seleciona o valor inteiro: digitar substitui, como numa planilha.
function focarEditor(el) {
  if (el && document.activeElement !== el) {
    el.focus()
    nextTick(() => el.select()) // depois do v-model preencher o valor
  }
}

const plural = (n, um, varios) => (n === 1 ? um : varios)

const vazio = (valor) => String(valor ?? '').trim() === ''
</script>

<template>
  <div class="upload-page min-h-dvh bg-[var(--black)] text-kairos-white">
    <AppHeader />

    <main class="kairos-container pt-8 pb-32 sm:pt-10">
      <div class="max-w-[46rem]">
        <h1 class="text-[clamp(1.75rem,3.2vw,2.5rem)] leading-[1.1] font-medium tracking-[-0.035em] text-balance">
          Validar planilha de clientes
        </h1>
        <p class="mt-3 text-kairos-muted text-pretty" :class="{ 'max-[56.1875em]:hidden': temDados }">
          O Kairos marca cada problema na célula onde ele está. Corrija aqui mesmo ou baixe a lista de erros para
          ajustar no Excel. O envio leva só as linhas sem erro; as que têm erro ficam de fora até serem corrigidas.
        </p>
      </div>

      <!-- Sem planilha carregada -->
      <section v-if="!temDados" class="mt-10 grid gap-8 lg:grid-cols-[minmax(0,1fr)_18rem]" aria-label="Enviar planilha">
        <div>
          <FileUploadCard :carregando="store.carregando" :invalido="!!store.erro" @files-change="escolherArquivo" />
          <p
            v-if="store.erro"
            role="alert"
            class="mt-4 rounded-[0.25rem] border border-kairos-blush/40 bg-kairos-blush/[0.06] px-4 py-3 text-sm text-kairos-blush"
          >
            {{ store.erro }}
          </p>
        </div>

        <aside class="border-t border-white/10 pt-6 text-sm lg:border-t-0 lg:border-l lg:pt-0 lg:pl-8">
          <h2 class="font-medium text-kairos-white">Colunas esperadas</h2>
          <ul class="mt-3 space-y-1.5 font-mono text-[0.85rem] text-kairos-muted">
            <li v-for="coluna in COLUNAS_ESPERADAS" :key="coluna">{{ TITULOS[coluna] }}</li>
          </ul>
          <p class="mt-4 text-kairos-muted">
            Código, consultor, segmento e nível são obrigatórios. Nome, e-mail e telefone também são aceitos.
            Um cliente pode ocupar várias linhas, uma por serviço.
          </p>
          <p class="mt-3 text-kairos-muted">
            Com a coluna <span class="text-kairos-white">Valor mensal</span>, ela vira a receita do cliente (as linhas dele se somam).
            Sem ela, a receita é estimada pelos
            <RouterLink to="/precos" class="link-acao">preços dos serviços</RouterLink>.
          </p>
          <div class="mt-6 flex flex-col items-start gap-3">
            <button type="button" class="link-acao" @click="store.baixarModelo()">
              <Download class="size-4" aria-hidden="true" /> Baixar modelo em branco
            </button>
            <button type="button" class="link-acao" @click="usarExemplo">
              <FileSpreadsheet class="size-4" aria-hidden="true" /> Testar com a planilha de exemplo (com erros)
            </button>
            <button type="button" class="link-acao" @click="usarExemploCompleto">
              <FileSpreadsheet class="size-4" aria-hidden="true" /> Testar com a planilha completa (sem erros)
            </button>
          </div>
        </aside>
      </section>

      <!-- Histórico de envios (tabela Telemetria) -->
      <section v-if="!temDados" class="mt-14" aria-labelledby="t-historico">
        <h2 id="t-historico" class="text-lg font-medium">
          Envios anteriores
          <span v-if="store.historico?.length" class="ml-1 font-mono text-[1rem] font-normal text-kairos-muted">{{ store.historico.length }}</span>
        </h2>
        <p v-if="store.erroHistorico" role="alert" class="mt-3 text-sm text-kairos-blush">
          {{ store.erroHistorico }}
          <button type="button" class="link-acao ml-2" @click="store.carregarHistorico()">Tentar de novo</button>
        </p>
        <p v-else-if="store.historico && !store.historico.length" class="mt-3 text-sm text-kairos-muted">
          Nenhuma planilha enviada ainda. Cada envio fica registrado aqui, com data, quantidade de registros e quem enviou.
        </p>
        <div v-else class="historico mt-4" :aria-busy="!store.historico">
          <table class="tabela">
            <thead>
              <tr>
                <th scope="col">Arquivo</th>
                <th scope="col" class="col-larga">Enviado por</th>
                <th scope="col" class="col-larga">Data</th>
                <th scope="col" class="direita">Registros</th>
              </tr>
            </thead>
            <tbody v-if="store.historico">
              <tr v-for="e in historicoVisivel" :key="e.id">
                <th scope="row" class="arquivo-nome">
                  <span class="block max-w-[32ch] truncate">{{ e.nomeArquivo }}</span>
                  <span class="sub">{{ e.consultor ?? '—' }} · {{ formatarDataHora(e.data) }}</span>
                </th>
                <td class="col-larga text-kairos-muted">{{ e.consultor ?? '—' }}</td>
                <td class="col-larga font-mono text-[0.85rem] text-kairos-muted">{{ formatarDataHora(e.data) }}</td>
                <td class="direita font-mono text-[0.85rem]">{{ e.registros }}</td>
              </tr>
            </tbody>
            <tbody v-else aria-hidden="true">
              <tr v-for="n in 3" :key="n"><td colspan="4"><span class="block h-5 rounded bg-white/5"></span></td></tr>
            </tbody>
          </table>
        </div>
        <button
          v-if="!historicoCompleto && (store.historico?.length ?? 0) > HISTORICO_INICIAL"
          type="button"
          class="link-acao mt-3"
          @click="historicoCompleto = true"
        >
          Ver todos os {{ store.historico.length }} envios
        </button>
      </section>

      <!-- Planilha carregada -->
      <template v-else>
        <section class="arquivo mt-8 grid items-center gap-x-8 gap-y-4 border-y border-white/10 py-4 grid-cols-[minmax(0,1fr)_auto] lg:grid-cols-[minmax(0,1fr)_auto_auto]" aria-label="Arquivo atual">
          <!-- No celular o nome ocupa a linha inteira e quebra, em vez de virar "planil…" ao lado dos botões. -->
          <div class="flex min-w-0 items-center gap-3 max-sm:col-span-2">
            <FileSpreadsheet class="size-5 shrink-0 text-kairos-muted" aria-hidden="true" />
            <p class="min-w-0 truncate font-medium max-sm:whitespace-normal max-sm:break-all" :title="store.nomeArquivo">{{ store.nomeArquivo }}</p>
            <p class="shrink-0 font-mono text-[0.78rem] text-kairos-muted">{{ store.arquivo?.size ? formatoTamanho(store.arquivo.size) : "" }}</p>
          </div>
          <dl class="resumo order-last col-span-2 grid grid-cols-4 gap-x-6 lg:order-none lg:col-span-1" aria-live="polite">
            <div><dt>Registros</dt><dd><Transition name="conta" mode="out-in"><span :key="store.totalLinhas">{{ store.totalLinhas }}</span></Transition></dd></div>
            <div><dt>Prontos</dt><dd><Transition name="conta" mode="out-in"><span :key="store.registrosValidos">{{ store.registrosValidos }}</span></Transition></dd></div>
            <div><dt>Com erro</dt><dd :class="{ 'text-kairos-blush': store.registrosComErro }"><Transition name="conta" mode="out-in"><span :key="store.registrosComErro">{{ store.registrosComErro }}</span></Transition></dd></div>
            <div><dt>Erros</dt><dd :class="{ 'text-kairos-blush': store.totalErros }"><Transition name="conta" mode="out-in"><span :key="store.totalErros">{{ store.totalErros }}</span></Transition></dd></div>
          </dl>
          <div class="flex items-center gap-2">
            <label class="botao-secundario cursor-pointer">
              <span>Trocar<span class="max-sm:hidden"> arquivo</span></span>
              <input type="file" accept=".csv,.xlsx,.xls" class="sr-only" @change="(e) => { escolherArquivo(e.target.files); e.target.value = '' }" />
            </label>
            <button type="button" class="botao-secundario" @click="store.limpar()">Limpar</button>
          </div>
        </section>

        <div class="mt-6 flex flex-wrap items-end justify-between gap-4">
          <div role="tablist" aria-label="Visualização" class="flex gap-6 border-b border-white/10">
            <button
              id="aba-planilha"
              role="tab"
              type="button"
              class="aba"
              :aria-selected="aba === 'planilha'"
              aria-controls="painel-planilha"
              @click="aba = 'planilha'"
            >
              Planilha
            </button>
            <button
              id="aba-erros"
              role="tab"
              type="button"
              class="aba"
              :aria-selected="aba === 'erros'"
              aria-controls="painel-erros"
              @click="aba = 'erros'"
            >
              Lista de erros <span class="font-mono text-[0.78rem] text-kairos-muted">{{ store.totalErros }}</span>
            </button>
          </div>

          <div class="flex flex-wrap items-center gap-2">
            <button v-if="store.totalCorrigiveis" type="button" class="botao-secundario" @click="corrigirTudo">
              <Wand2 class="size-4" aria-hidden="true" />
              <span class="sm:hidden">Corrigir</span><span class="max-sm:hidden">Aplicar correções automáticas</span>
              <span class="font-mono text-[0.78rem]">{{ store.totalCorrigiveis }}</span>
            </button>
            <button v-if="store.totalErros" type="button" class="botao-secundario" @click="store.exportarErros()">
              <Download class="size-4" aria-hidden="true" /> <span>Baixar erros<span class="max-sm:hidden"> (.csv)</span></span>
            </button>
            <label v-if="aba === 'planilha' && !tipoFiltro && store.totalErros" class="flex min-h-10 cursor-pointer items-center gap-2 px-1 text-sm text-kairos-muted sm:ml-2">
              <input v-model="soComErro" type="checkbox" class="caixa" />
              Só linhas com erro
            </label>
          </div>
        </div>

        <div v-if="store.totalErros" class="filtros mt-5 flex items-center gap-2" role="group" aria-label="Filtrar por tipo de erro">
          <button type="button" class="filtro" :aria-pressed="tipoFiltro === ''" @click="tipoFiltro = ''">Todos os tipos</button>
          <button
            v-for="item in store.errosPorTipo"
            :key="item.tipo"
            type="button"
            class="filtro"
            :aria-pressed="tipoFiltro === item.tipo"
            :disabled="!item.quantidade"
            @click="tipoFiltro = tipoFiltro === item.tipo ? '' : item.tipo"
          >
            {{ item.descricao }} <span class="font-mono text-[0.78rem]">{{ item.quantidade }}</span>
          </button>
        </div>
        <p v-else class="mt-5 text-sm text-kairos-white" role="status">
          Nenhum erro. {{ store.totalLinhas === 1 ? 'O registro está pronto' : `Os ${store.totalLinhas} registros estão prontos` }} para envio.
        </p>

        <!-- Aba planilha -->
        <section v-show="aba === 'planilha'" id="painel-planilha" role="tabpanel" aria-labelledby="aba-planilha" class="mt-4">
          <div class="inspecao" aria-live="polite">
            <template v-if="inspecao">
              <span class="font-mono text-[0.78rem] text-kairos-muted">{{ inspecao.endereco }} · {{ inspecao.campo }}</span>
              <span class="max-w-[24ch] truncate font-mono text-[0.85rem]" :class="inspecao.valor ? 'text-kairos-white' : 'italic text-kairos-muted'">
                {{ inspecao.valor || 'vazio' }}
              </span>
              <span v-if="inspecao.erros.length" class="text-kairos-blush">
                {{ inspecao.erros.map((e) => e.mensagem).join(' ') }}
              </span>
              <span v-else class="text-kairos-muted">Sem problemas nesta célula.</span>
            </template>
            <span v-else class="text-kairos-muted">
              Selecione uma célula para ver o problema. Enter ou duplo clique edita; Esc cancela.
            </span>
          </div>

          <div class="tabela-wrap">
            <table class="tabela tabela-dados" :style="{ minWidth: larguraTabela }">
              <colgroup>
                <col style="width: 4.5rem" />
                <col v-for="coluna in store.colunas" :key="coluna" :style="{ width: largura(coluna) }" />
                <col style="width: 3.5rem" />
              </colgroup>
              <thead>
                <tr>
                  <th scope="col" class="col-linha">Linha</th>
                  <th v-for="coluna in store.colunas" :key="coluna" scope="col">{{ rotulo(coluna) }}</th>
                  <th scope="col" class="col-acao"><span class="sr-only">Ações</span></th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="indice in linhasDaPagina" :key="indice" :class="{ 'tem-erro': linhaTemErro(indice) }">
                  <th scope="row" class="col-linha">
                    {{ linhaDaPlanilha(indice) }}
                  </th>
                  <td
                    v-for="coluna in store.colunas"
                    :key="coluna"
                    :data-celula="`${indice}:${coluna}`"
                    :tabindex="editando?.indice === indice && editando?.campo === coluna ? -1 : 0"
                    :class="{
                      'com-erro': errosDaCelula(indice, coluna).length,
                      numerica: coluna === 'codigo_cliente' || coluna === 'telefone',
                      ativa: celulaAtiva?.indice === indice && celulaAtiva?.campo === coluna,
                    }"
                    :aria-invalid="errosDaCelula(indice, coluna).length ? 'true' : undefined"
                    @focus="celulaAtiva = { indice, campo: coluna }"
                    @dblclick="editar(indice, coluna)"
                    @keydown="aoTeclar($event, indice, coluna)"
                  >
                    <input
                      v-if="editando?.indice === indice && editando?.campo === coluna"
                      :ref="focarEditor"
                      v-model="rascunho"
                      class="editor"
                      :aria-label="`${rotulo(coluna)}, linha ${linhaDaPlanilha(indice)}`"
                      @keydown.enter.prevent="confirmar"
                      @keydown.esc.prevent="cancelar"
                      @blur="confirmar"
                    />
                    <span v-else-if="vazio(store.dadosTratados[indice][coluna])" class="vazio">vazio</span>
                    <span v-else class="valor">{{ store.dadosTratados[indice][coluna] }}</span>
                  </td>
                  <td class="col-acao">
                    <button
                      type="button"
                      class="remover"
                      :aria-label="`Remover linha ${linhaDaPlanilha(indice)}`"
                      title="Remover linha"
                      @click="removerLinha(indice)"
                    >
                      <Trash2 class="size-4" aria-hidden="true" />
                    </button>
                  </td>
                </tr>
                <tr v-if="!linhasDaPagina.length">
                  <td :colspan="store.colunas.length + 2" class="sem-linhas">Nenhuma linha com esse tipo de erro.</td>
                </tr>
              </tbody>
            </table>
          </div>

          <nav v-if="totalPaginas > 1" class="mt-3 flex items-center justify-end gap-3 text-sm text-kairos-muted" aria-label="Páginas da planilha">
            <span class="font-mono text-[0.78rem]">
              {{ pagina * POR_PAGINA + 1 }}–{{ Math.min((pagina + 1) * POR_PAGINA, linhasVisiveis.length) }} de {{ linhasVisiveis.length }}
            </span>
            <button type="button" class="botao-icone" :disabled="pagina === 0" aria-label="Página anterior" @click="pagina--">
              <ChevronLeft class="size-4" aria-hidden="true" />
            </button>
            <button type="button" class="botao-icone" :disabled="pagina >= totalPaginas - 1" aria-label="Próxima página" @click="pagina++">
              <ChevronRight class="size-4" aria-hidden="true" />
            </button>
          </nav>
        </section>

        <!-- Aba lista de erros -->
        <section v-show="aba === 'erros'" id="painel-erros" role="tabpanel" aria-labelledby="aba-erros" class="mt-4">
          <div class="tabela-wrap">
            <table class="tabela">
              <thead>
                <tr>
                  <th scope="col" class="col-linha">Linha</th>
                  <th scope="col">Campo</th>
                  <th scope="col">Tipo</th>
                  <th scope="col">Descrição</th>
                  <th scope="col" class="col-acao"><span class="sr-only">Ir para a célula</span></th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(erro, i) in errosListados" :key="`${erro.linha}-${erro.campo}-${erro.tipo}-${i}`">
                  <td class="col-linha">{{ erro.linha }}</td>
                  <td>{{ rotulo(erro.campo) }}</td>
                  <td class="text-kairos-muted">{{ TIPOS_ERRO[erro.tipo] }}</td>
                  <td class="descricao">{{ erro.mensagem }}</td>
                  <td class="col-acao">
                    <button type="button" class="link-acao whitespace-nowrap" @click="irPara(erro)">Corrigir</button>
                  </td>
                </tr>
                <tr v-if="!errosListados.length">
                  <td colspan="5" class="sem-linhas">Nenhum erro encontrado.</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </template>
    </main>

    <!-- Barra de envio -->
    <div v-if="temDados" class="envio">
      <div class="kairos-container flex flex-wrap items-center justify-between gap-x-6 gap-y-3 py-4">
        <p class="text-sm" role="status">
          <template v-if="store.envio.estado === 'enviado'">
            <strong class="font-mono font-normal">{{ store.envio.resultado.criados + store.envio.resultado.atualizados }}</strong>
            {{ plural(store.envio.resultado.criados + store.envio.resultado.atualizados, 'cliente gravado', 'clientes gravados') }} no Kairos:
            {{ store.envio.resultado.criados }} {{ plural(store.envio.resultado.criados, 'novo', 'novos') }},
            {{ store.envio.resultado.atualizados }} {{ plural(store.envio.resultado.atualizados, 'atualizado', 'atualizados') }}.
            <span v-if="store.envio.resultado.foraDoEnvio" class="text-kairos-muted">
              {{ store.envio.resultado.foraDoEnvio }} {{ plural(store.envio.resultado.foraDoEnvio, 'linha com erro ficou', 'linhas com erro ficaram') }} de fora.
            </span>
            <span v-if="store.envio.resultado.descartados?.length" class="text-kairos-muted">
              {{ store.envio.resultado.descartados.length }} {{ plural(store.envio.resultado.descartados.length, 'dado descartado', 'dados descartados') }} na limpeza.
            </span>
          </template>
          <template v-else-if="store.envio.estado === 'erro'">
            <span class="text-kairos-blush">{{ store.envio.mensagem }}</span>
          </template>
          <template v-else-if="store.envio.estado === 'enviando'">
            Enviando {{ store.linhasValidas.length }} {{ plural(store.linhasValidas.length, 'registro', 'registros') }}…
          </template>
          <template v-else-if="!store.linhasValidas.length">
            Corrija <strong class="font-mono font-normal text-kairos-blush">{{ store.totalErros }}</strong>
            {{ store.totalErros === 1 ? 'erro' : 'erros' }} em
            <strong class="font-mono font-normal">{{ store.registrosComErro }}</strong>
            {{ store.registrosComErro === 1 ? 'registro' : 'registros' }} para liberar o envio.
          </template>
          <template v-else-if="store.linhasBloqueadas.size">
            <strong class="font-mono font-normal">{{ store.clientesValidos }}</strong> {{ plural(store.clientesValidos, 'cliente pronto', 'clientes prontos') }} para envio.
            <span class="text-kairos-muted">
              <strong class="font-mono font-normal text-kairos-blush">{{ store.linhasBloqueadas.size }}</strong>
              {{ plural(store.linhasBloqueadas.size, 'linha com erro fica', 'linhas com erro ficam') }} de fora até {{ store.linhasBloqueadas.size === 1 ? 'ser corrigida' : 'serem corrigidas' }}.
            </span>
          </template>
          <template v-else>
            <strong class="font-mono font-normal">{{ store.totalClientes }}</strong> {{ plural(store.totalClientes, 'cliente pronto', 'clientes prontos') }} para envio
            <span class="text-kairos-muted">({{ store.totalLinhas }} {{ plural(store.totalLinhas, 'linha', 'linhas') }})</span>.
          </template>
        </p>
        <RouterLink v-if="store.envio.estado === 'enviado'" to="/painel" class="botao-primario">
          Ver no painel <ArrowRight class="size-4" aria-hidden="true" />
        </RouterLink>
        <button
          v-else
          type="button"
          class="botao-primario"
          :disabled="!store.linhasValidas.length || store.envio.estado === 'enviando'"
          @click="store.enviarParaBackend()"
        >
          <Send class="size-4" aria-hidden="true" />
          {{ store.envio.estado === 'erro' ? 'Tentar de novo' : store.envio.estado === 'enviando' ? 'Enviando…'
            : store.linhasBloqueadas.size ? 'Enviar linhas válidas' : 'Enviar ao Kairos' }}
        </button>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* Histórico de envios */
.historico {
  overflow-x: auto;
  border: 1px solid var(--line);
  border-radius: 0.7rem;
  background: var(--black-soft);
}
.historico .arquivo-nome {
  font-weight: 500;
}
.historico .direita {
  text-align: right;
}
.historico .sub {
  display: none;
  margin-top: 0.15rem;
  font-size: 0.85rem;
  font-weight: 400;
  color: var(--muted);
}
/* Até 899px as quatro colunas não cabem: quem enviou e a data vão para baixo do nome, e o nome quebra
   em vez de empurrar a coluna Registros para fora. */
@media (max-width: 56.1875em) {
  .historico .col-larga {
    display: none;
  }
  .historico .sub {
    display: block;
  }
  .historico .arquivo-nome {
    white-space: normal;
  }
  .historico .arquivo-nome .truncate {
    max-width: none;
    white-space: normal;
    overflow-wrap: anywhere;
  }
}

.upload-page {
  caret-color: var(--white);
  font-variant-numeric: tabular-nums;
}

.upload-page :deep(*) {
  scrollbar-color: rgba(255, 255, 255, 0.22) transparent;
  scrollbar-width: thin;
}

.link-acao {
  display: inline-flex;
  align-items: center;
  gap: 0.5rem;
  color: var(--white);
  text-decoration: underline;
  text-decoration-color: rgba(244, 242, 237, 0.35);
  text-underline-offset: 0.3em;
  transition: text-decoration-color 0.2s var(--ease-out);
}
.link-acao:hover {
  text-decoration-color: var(--white);
}

.botao-secundario,
.botao-primario,
.botao-icone {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.5rem;
  min-height: 2.5rem;
  border-radius: 0.25rem;
  font-size: 0.875rem;
  font-weight: 500;
  transition: background-color 0.2s var(--ease-out), border-color 0.2s var(--ease-out), color 0.2s var(--ease-out);
}
.botao-secundario {
  padding-inline: 0.9rem;
  border: 1px solid rgba(255, 255, 255, 0.18);
  color: var(--white);
}
.botao-secundario:hover {
  border-color: rgba(255, 255, 255, 0.5);
  background: rgba(255, 255, 255, 0.04);
}
.botao-secundario:focus-within {
  outline: 2px solid var(--white);
  outline-offset: 2px;
}
.botao-icone {
  width: 2.5rem;
  border: 1px solid rgba(255, 255, 255, 0.18);
  color: var(--white);
}
.botao-icone:disabled {
  opacity: 0.35;
}
.botao-primario {
  min-height: 2.75rem;
  padding-inline: 1.4rem;
  border-radius: 999px;
  background: var(--white);
  color: var(--black);
  font-weight: 600;
}
.botao-primario:hover:not(:disabled) {
  background: var(--paper);
}
.botao-primario:disabled {
  background: rgba(255, 255, 255, 0.1);
  color: var(--muted);
  cursor: not-allowed;
}

.resumo dt {
  font-size: 0.75rem;
  color: var(--muted);
  white-space: nowrap;
}
.resumo dd {
  margin-top: 0.2rem;
  font-family: var(--font-mono);
  font-size: 1.3rem;
  line-height: 1;
  letter-spacing: -0.02em;
  transition: color 0.3s var(--ease-out);
}

.aba {
  position: relative;
  padding-bottom: 0.75rem;
  font-size: 1rem;
  color: var(--muted);
  transition: color 0.2s var(--ease-out);
}
.aba:hover,
.aba[aria-selected='true'] {
  color: var(--white);
}
.aba[aria-selected='true']::after {
  position: absolute;
  inset: auto 0 -1px;
  height: 1px;
  background: var(--white);
  content: '';
}

.filtros {
  flex-wrap: wrap;
}
@media (max-width: 56.1875em) {
  .filtros {
    flex-wrap: nowrap;
    margin-inline: calc(var(--gutter) * -1);
    padding: 0.15rem var(--gutter);
    overflow-x: auto;
  }
  .filtros > * {
    flex-shrink: 0;
  }
}

.filtro {
  display: inline-flex;
  align-items: center;
  gap: 0.45rem;
  min-height: 2.25rem;
  padding-inline: 0.8rem;
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 999px;
  font-size: 0.85rem;
  color: var(--muted);
  transition: color 0.2s var(--ease-out), border-color 0.2s var(--ease-out), background-color 0.2s var(--ease-out);
}
.filtro:hover:not(:disabled) {
  color: var(--white);
  border-color: rgba(255, 255, 255, 0.4);
}
.filtro[aria-pressed='true'] {
  border-color: var(--white);
  background: var(--white);
  color: var(--black);
}
.filtro:disabled {
  opacity: 0.4;
}

.caixa {
  width: 1rem;
  height: 1rem;
  accent-color: var(--white);
}

.inspecao {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 0.35rem 1rem;
  min-height: 3rem;
  padding: 0.85rem 1rem;
  border: 1px solid var(--line);
  border-bottom: 0;
  border-radius: 0.7rem 0.7rem 0 0;
  background: var(--black-soft);
  font-size: 0.875rem;
}

.tabela-wrap {
  overflow-x: auto;
  border: 1px solid var(--line);
  border-radius: 0 0 0.7rem 0.7rem;
}
#painel-erros .tabela-wrap {
  border-radius: 0.7rem;
}

.tabela {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  font-size: 0.875rem;
}
.tabela th,
.tabela td {
  padding: 0.7rem 1rem;
  border-top: 1px solid var(--line);
  text-align: left;
  white-space: nowrap;
}
.tabela thead th {
  position: sticky;
  top: 0;
  z-index: 2;
  border-top: 0;
  background: var(--panel);
  font-size: 0.85rem;
  font-weight: 500;
  color: var(--muted);
}
.tabela td.descricao {
  min-width: 22rem;
  white-space: normal;
}

.col-linha {
  position: sticky;
  left: 0;
  z-index: 1;
  width: 4.5rem;
  background: var(--black);
  font-family: var(--font-mono);
  font-size: 0.78rem;
  font-weight: 400;
  color: var(--muted);
}
thead .col-linha {
  z-index: 3;
}
.tem-erro .col-linha {
  color: var(--blush);
}
.col-acao {
  width: 3rem;
  text-align: right;
}

.tabela tbody td,
.tabela tbody th {
  outline-offset: -2px;
}
.tabela tbody td:focus-visible,
.tabela tbody th:focus-visible {
  outline: 2px solid var(--white);
}

.tabela tbody td[data-celula] {
  cursor: cell;
  box-shadow: inset 0 0 0 1px transparent;
  transition: background-color 0.45s var(--ease-out), box-shadow 0.45s var(--ease-out), color 0.45s var(--ease-out);
}
.tabela tbody td.com-erro {
  background: rgba(254, 200, 200, 0.08);
  box-shadow: inset 0 0 0 1px rgba(254, 200, 200, 0.55);
  color: var(--blush);
}
.tabela tbody td.ativa {
  box-shadow: inset 0 0 0 2px var(--white);
}
.tabela tbody td.com-erro.ativa {
  background: rgba(254, 200, 200, 0.14);
  box-shadow: inset 0 0 0 2px var(--blush);
}
.numerica {
  font-family: var(--font-mono);
  font-size: 0.85rem;
}
.vazio {
  font-style: italic;
  color: rgba(254, 200, 200, 0.7);
}
td:not(.com-erro) > .vazio {
  color: var(--muted-dark);
}

.tabela-dados {
  table-layout: fixed;
}
.tabela-dados td {
  position: relative;
  overflow: hidden;
  text-overflow: ellipsis;
}
.direita {
  text-align: right !important;
}
.editor {
  position: absolute;
  inset: 0.3rem 0.4rem;
  padding: 0 0.55rem;
  text-align: inherit;
  border: 1px solid var(--white);
  border-radius: 0.25rem;
  background: var(--black);
  color: var(--white);
  outline: none;
}

.remover {
  display: inline-grid;
  place-items: center;
  width: 2rem;
  height: 2rem;
  border-radius: 0.25rem;
  color: var(--muted-dark);
  transition: color 0.2s var(--ease-out), background-color 0.2s var(--ease-out);
}
.remover:hover,
.remover:focus-visible {
  color: var(--blush);
  background: rgba(254, 200, 200, 0.08);
}
.tem-erro .remover {
  color: var(--muted);
}

.sem-linhas {
  padding: 2rem 1rem !important;
  text-align: center !important;
  color: var(--muted);
}

.envio {
  position: fixed;
  inset: auto 0 0;
  z-index: 10;
  border-top: 1px solid var(--line);
  background: rgba(10, 9, 9, 0.92);
  backdrop-filter: blur(12px);
}

.conta-enter-active,
.conta-leave-active {
  display: inline-block;
  transition: transform 0.18s var(--ease-out), opacity 0.18s var(--ease-out);
}
.conta-enter-from {
  opacity: 0;
  transform: translateY(0.35em);
}
.conta-leave-to {
  opacity: 0;
  transform: translateY(-0.35em);
}

@media (prefers-reduced-motion: reduce) {
  .upload-page :deep(*) {
    transition-duration: 0.01ms !important;
  }
}
</style>
