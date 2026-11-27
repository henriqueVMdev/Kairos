import { defineStore } from 'pinia'
// A biblioteca de Excel (xlsx, cerca de 430 kB) só é baixada quando alguém lê, exporta ou baixa uma planilha:
// abrir a tela /upload fica leve. Depois da primeira vez o navegador reaproveita o mesmo arquivo.
const carregarXLSX = () => import('xlsx')
import { uploadService } from '../services/uploadService.js'

// Colunas da planilha da empresa (ver AGENTS.md): consultor responsável, código do cliente, segmento,
// nível, faixa de faturamento e serviços contratados. Nome, e-mail e telefone são opcionais.
export const COLUNAS_ESPERADAS = ['consultor', 'codigo_cliente', 'segmento', 'nivel', 'faixa_faturamento', 'servicos']
export const COLUNAS_OPCIONAIS = ['nome', 'email', 'telefone', 'valor_mensal']
const CAMPOS_OBRIGATORIOS = ['codigo_cliente', 'consultor', 'segmento', 'nivel']
const REGEX_EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/

// Títulos para o modelo em branco e para a tela. Também são aceitos na leitura (ver APELIDOS).
export const TITULOS = {
  consultor: 'Consultor responsável',
  codigo_cliente: 'Código do cliente',
  segmento: 'Segmento',
  nivel: 'Nível',
  faixa_faturamento: 'Faixa de faturamento',
  servicos: 'Serviços contratados',
  nome: 'Nome',
  email: 'E-mail',
  telefone: 'Telefone',
  valor_mensal: 'Valor mensal'
}

// A planilha é preenchida à mão por pessoas diferentes: o mesmo cabeçalho aparece escrito de vários jeitos.
// Chave = cabeçalho normalizado (sem acento, minúsculo, espaços viram _); valor = nome interno da coluna.
// ponytail: lista montada pelo AGENTS.md, sem a planilha real; acrescentar aqui os títulos que aparecerem.
const APELIDOS = {
  consultor: 'consultor', consultor_responsavel: 'consultor', responsavel: 'consultor',
  codigo_cliente: 'codigo_cliente', codigo_do_cliente: 'codigo_cliente', codigo: 'codigo_cliente',
  cod_cliente: 'codigo_cliente', cod: 'codigo_cliente', cliente_cti: 'codigo_cliente', id_cliente: 'codigo_cliente',
  segmento: 'segmento', segmento_de_atuacao: 'segmento', setor: 'segmento',
  nivel: 'nivel', nivel_do_cliente: 'nivel', nivel_cliente: 'nivel', classificacao: 'nivel',
  faixa_faturamento: 'faixa_faturamento', faixa_de_faturamento: 'faixa_faturamento',
  faixa_de_faturamento_anual: 'faixa_faturamento', faturamento_anual: 'faixa_faturamento', faturamento: 'faixa_faturamento',
  servicos: 'servicos', servicos_contratados: 'servicos', servico: 'servicos', servicos_contratado: 'servicos',
  nome: 'nome', nome_do_cliente: 'nome', razao_social: 'nome', empresa: 'nome', cliente: 'nome',
  email: 'email', telefone: 'telefone', fone: 'telefone', celular: 'telefone',
  // Valor que o cliente paga por mês: vira a receita dele no Kairos (sem ele, a receita é estimada pelos preços).
  valor_mensal: 'valor_mensal', valor: 'valor_mensal', mensalidade: 'valor_mensal', receita_mensal: 'valor_mensal',
  valor_do_contrato: 'valor_mensal', valor_contrato: 'valor_mensal', valor_mensal_r: 'valor_mensal'
}

// Chave = texto sem acento e em maiúsculas; valor = forma padronizada.
// Segmentos fora desta lista são aceitos (a base tem "etc."), só a escrita é conferida.
const SEGMENTOS = {
  'IND.': 'Indústria',
  IND: 'Indústria',
  INDUSTRIA: 'Indústria',
  COM: 'Comércio',
  'COM.': 'Comércio',
  COMERCIO: 'Comércio',
  SERV: 'Serviços',
  'SERV.': 'Serviços',
  SERVICO: 'Serviços',
  SERVICOS: 'Serviços'
}

export const TIPOS_ERRO = {
  vazio: 'Campos vazios',
  espacos: 'Espaços desnecessários',
  duplicado: 'Códigos repetidos',
  email: 'E-mails inválidos',
  padrao: 'Dados fora do padrão',
  padronizacao: 'Textos a padronizar'
}

const semAcento = (texto) => texto.normalize('NFD').replace(/[̀-ͯ]/g, '')

// "Código do Cliente " -> "codigo_do_cliente" -> "codigo_cliente" (pelo APELIDOS)
const normalizarChave = (chave) => {
  const base = semAcento(String(chave).trim().toLowerCase()).replace(/-/g, '').replace(/[^a-z0-9]+/g, '_').replace(/^_|_$/g, '')
  return APELIDOS[base] ?? base
}

// Lê a linha e troca os cabeçalhos pelos nomes internos. Código vira texto: o Excel lê "1001" como número.
const normalizarLinha = (linha) => {
  const nova = Object.fromEntries(Object.entries(linha).map(([chave, valor]) => [normalizarChave(chave), valor]))
  if (typeof nova.codigo_cliente === 'number') nova.codigo_cliente = String(nova.codigo_cliente)
  return nova
}

const padronizarSegmento = (valor) => SEGMENTOS[semAcento(valor.trim().toUpperCase())]

// "ANA RIBEIRO" -> "Ana Ribeiro" ; "da silva" -> "da Silva" (preposições ficam minúsculas)
const PREPOSICOES = new Set(['da', 'de', 'do', 'das', 'dos', 'e'])
const tituloProprio = (texto) =>
  texto
    .toLowerCase()
    .split(/\s+/)
    .map((p, i) => (i > 0 && PREPOSICOES.has(p) ? p : p.charAt(0).toUpperCase() + p.slice(1)))
    .join(' ')

// Texto todo em maiúsculas ou todo em minúsculas (e com letras): precisa padronizar.
const capitalizacaoRuim = (texto) => /[a-zà-ú]/i.test(texto) && (texto === texto.toUpperCase() || texto === texto.toLowerCase())

// "1.234,56", "R$ 1.234", 1234 -> número ; qualquer coisa com letras -> NaN
// ponytail: assume formato brasileiro quando vier como texto
const paraNumero = (valor) =>
  typeof valor === 'number' ? valor : Number(String(valor).replace(/[R$\s.]/g, '').replace(',', '.'))
// A faixa é um número exato quando só tem dígitos, pontuação e R$ ("150.000", "-500"); senão é texto de faixa.
const ehNumero = (valor) => typeof valor === 'number' || /^[\sR$\d.,-]+$/.test(String(valor))

// "Link dedicado; Telefonia IP" -> ["Link dedicado", "Telefonia IP"]
export const separarServicos = (texto) =>
  String(texto ?? '')
    .split(/[,;|/\n]/)
    .map((s) => s.trim().replace(/\s{2,}/g, ' '))
    .filter(Boolean)

const chaveComparacao = (valor) => semAcento(String(valor ?? '').trim().toLowerCase()).replace(/\s+/g, ' ')

// A mesma empresa pode aparecer em várias linhas (uma por serviço contratado).
// Junta as linhas de mesmo código num cliente só, com a lista de serviços sem repetição.
export function agruparPorCodigo(linhas) {
  const porCodigo = new Map()
  for (const linha of linhas) {
    const codigo = String(linha.codigo_cliente ?? '').trim()
    if (!porCodigo.has(codigo)) porCodigo.set(codigo, { linha, servicos: [], valor: null })
    const grupo = porCodigo.get(codigo)
    // Valor mensal: cada linha pode trazer o valor de um serviço; as linhas do mesmo cliente se somam.
    const valor = linha.valor_mensal
    if (valor !== undefined && valor !== '' && valor !== null && ehNumero(valor) && !Number.isNaN(paraNumero(valor))) {
      grupo.valor = (grupo.valor ?? 0) + paraNumero(valor)
    }
    for (const servico of separarServicos(linha.servicos)) {
      if (!grupo.servicos.some((s) => chaveComparacao(s) === chaveComparacao(servico))) grupo.servicos.push(servico)
    }
  }
  return [...porCodigo.entries()].map(([codigo, { linha, servicos, valor }]) => {
    const texto = (campo) => String(linha[campo] ?? '').trim()
    const faixa = linha.faixa_faturamento
    const numerica = faixa !== '' && faixa != null && ehNumero(faixa)
    return {
      codigo,
      consultor: texto('consultor'),
      segmento: texto('segmento'),
      nivel: texto('nivel').toUpperCase() || null,
      faixaFaturamento: numerica || !texto('faixa_faturamento') ? null : texto('faixa_faturamento'),
      faturamento: numerica ? paraNumero(faixa) : null,
      servicos,
      nome: texto('nome') || null,
      email: texto('email') || null,
      telefone: texto('telefone') || null,
      valorMensal: valor
    }
  })
}

// A última planilha fica salva no navegador para sobreviver ao F5.
// try/catch: o localStorage pode estar bloqueado (aba anônima, Node nos testes).
// "_v2": a planilha salva no formato antigo (nome/e-mail/faturamento) é ignorada.
const CHAVE_SALVA = 'kairos_planilha_v2'
function lerSalvo() {
  try {
    return JSON.parse(localStorage.getItem(CHAVE_SALVA)) ?? null
  } catch {
    return null
  }
}

// Linha 1 da planilha é o cabeçalho, então o registro de índice 0 está na linha 2.
export const linhaDaPlanilha = (indice) => indice + 2

export const useUploadStore = defineStore('upload', {
  // STATE: arquivo, dados lidos e erros encontrados.
  state: () => {
    const salvo = lerSalvo()
    return {
      validado: false,
      carregando: false,
      arquivo: salvo?.arquivo ?? null, // File, ou { name, size } quando restaurado do navegador
      dadosOriginais: salvo?.dadosOriginais ?? [], // como veio do arquivo, nunca muda
      dadosTratados: salvo?.dadosTratados ?? [], // cópia que o consultor corrige
      erro: '', // erro do arquivo (formato, leitura, colunas)
      errosDadosPlanilha: [], // erros nos dados: { linha, campo, mensagem, tipo, corrigivel }
      // envio ao backend: estado 'parado' | 'enviando' | 'enviado' | 'erro'
      // Restaura só o envio concluído: assim, depois do F5, a planilha já enviada não pede um segundo envio.
      envio: salvo?.envio?.estado === 'enviado' ? salvo.envio : { estado: 'parado', mensagem: '', resultado: null },
      // Histórico de envios (GET /api/telemetria): null = ainda não carregou. Não vai para o localStorage.
      historico: null,
      erroHistorico: ''
    }
  },

  // GETTERS: informações derivadas do state.
  getters: {
    totalLinhas: (state) => state.dadosTratados.length,

    // Colunas na ordem da planilha da empresa; colunas extras (que não conhecemos) vão para o fim.
    colunas: (state) => {
      if (!state.dadosTratados.length) return []
      const presentes = new Set(state.dadosTratados.flatMap((l) => Object.keys(l)))
      const conhecidas = [...COLUNAS_ESPERADAS, ...COLUNAS_OPCIONAIS].filter((c) => presentes.has(c))
      return [...conhecidas, ...[...presentes].filter((c) => !conhecidas.includes(c))]
    },

    nomeArquivo: (state) => state.arquivo?.name ?? '',

    totalErros: (state) => state.errosDadosPlanilha.length,

    // Um registro com vários erros conta uma vez só.
    registrosComErro: (state) => new Set(state.errosDadosPlanilha.map((e) => e.linha)).size,

    registrosValidos() {
      return this.totalLinhas - this.registrosComErro
    },

    // Quantos clientes diferentes a planilha tem (linhas de mesmo código contam uma vez).
    totalClientes: (state) => new Set(state.dadosTratados.map((l) => String(l.codigo_cliente ?? '').trim()).filter(Boolean)).size,

    errosPorTipo: (state) =>
      Object.entries(TIPOS_ERRO).map(([tipo, descricao]) => ({
        tipo,
        descricao,
        quantidade: state.errosDadosPlanilha.filter((e) => e.tipo === tipo).length
      })),

    totalCorrigiveis: (state) => state.errosDadosPlanilha.filter((e) => e.corrigivel).length,

    // Linhas da planilha com erro que impede o envio (campo vazio, e-mail inválido, código em conflito...).
    // Erros "corrigíveis" (espaços, maiúsculas, sinônimo de segmento) não impedem: o Python padroniza na limpeza.
    linhasBloqueadas: (state) => new Set(state.errosDadosPlanilha.filter((e) => !e.corrigivel).map((e) => e.linha)),

    // As linhas que vão para o Kairós: só as válidas. As outras ficam de fora até serem corrigidas.
    linhasValidas() {
      return this.dadosTratados.filter((_, indice) => !this.linhasBloqueadas.has(linhaDaPlanilha(indice)))
    },

    clientesValidos() {
      return new Set(this.linhasValidas.map((l) => String(l.codigo_cliente ?? '').trim()).filter(Boolean)).size
    },

    // Erros agrupados por linha da planilha, para marcar a tabela sem varrer a lista a cada célula.
    errosPorLinha: (state) => {
      const mapa = new Map()
      for (const e of state.errosDadosPlanilha) {
        if (!mapa.has(e.linha)) mapa.set(e.linha, [])
        mapa.get(e.linha).push(e)
      }
      return mapa
    }
  },

  // ACTIONS: leitura, validação, correção e limpeza.
  actions: {
    async lerArquivo(file) {
      this.limpar()
      if (!file) return
      this.arquivo = file

      const extensao = file.name.split('.').pop()?.toLowerCase()
      if (!['xlsx', 'xls', 'csv'].includes(extensao)) {
        this.erro = `"${file.name}" não é uma planilha. Envie um arquivo .xlsx, .xls ou .csv.`
        return
      }

      this.carregando = true
      try {
        const XLSX = await carregarXLSX()
        // CSV é lido como texto para manter os acentos (UTF-8).
        const workbook = extensao === 'csv'
          // raw: true = cada célula do CSV fica como TEXTO. Sem isso a biblioteca lê números no formato
          // americano ("1.800" viraria 1,8 e "900,50" viraria 90050); a conversão brasileira é o paraNumero.
          ? XLSX.read(await file.text(), { type: 'string', raw: true })
          : XLSX.read(await file.arrayBuffer(), { type: 'array' })

        const worksheet = workbook.Sheets[workbook.SheetNames[0]]
        const linhas = XLSX.utils.sheet_to_json(worksheet, { defval: '' }).map(normalizarLinha)

        if (!linhas.length) {
          this.erro = 'A planilha está vazia. Confira se os dados estão na primeira aba, logo abaixo do cabeçalho.'
          return
        }

        const faltando = CAMPOS_OBRIGATORIOS.filter((campo) => !(campo in linhas[0]))
        if (faltando.length) {
          this.erro = `Não encontrei as colunas: ${faltando.map((c) => TITULOS[c]).join(', ')}. ` +
            'Confira o cabeçalho ou baixe o modelo em branco.'
          return
        }

        this.dadosOriginais = linhas
        this.dadosTratados = linhas.map((linha) => ({ ...linha }))
        this.validarDados()
      } catch (error) {
        console.error(error)
        this.erro = 'Não foi possível ler o arquivo. Ele pode estar corrompido ou protegido por senha.'
      } finally {
        this.carregando = false
      }
    },

    registrarErro(linha, campo, mensagem, tipo, corrigivel = false) {
      this.errosDadosPlanilha.push({ linha, campo, mensagem, tipo, corrigivel })
    },

    // Analisa os dados que o consultor está corrigindo e registra cada problema encontrado.
    validarDados() {
      this.errosDadosPlanilha = []
      const vistos = new Map() // código -> { linha, consultor, segmento, nivel, faixa }
      const emails = new Map() // e-mail (minúsculo) -> { linha, codigo }: o banco não aceita o mesmo e-mail em dois clientes

      this.dadosTratados.forEach((linha, indice) => {
        const numeroLinha = linhaDaPlanilha(indice)
        const texto = (campo) => String(linha[campo] ?? '').trim()

        for (const campo of CAMPOS_OBRIGATORIOS) {
          if (!texto(campo)) {
            this.registrarErro(numeroLinha, campo, 'Campo obrigatório vazio.', 'vazio')
          }
        }

        for (const [campo, valor] of Object.entries(linha)) {
          if (typeof valor === 'string' && valor.trim() && (valor !== valor.trim() || /\s{2,}/.test(valor))) {
            this.registrarErro(numeroLinha, campo, 'Espaços sobrando no começo, no fim ou entre palavras.', 'espacos', true)
          }
        }

        const consultor = texto('consultor')
        if (consultor && capitalizacaoRuim(consultor)) {
          this.registrarErro(numeroLinha, 'consultor', `Escreva como nome próprio: "${tituloProprio(consultor)}".`, 'padronizacao', true)
        }

        const segmento = texto('segmento')
        const segmentoPadrao = segmento && padronizarSegmento(segmento)
        if (segmentoPadrao && segmento !== segmentoPadrao) {
          this.registrarErro(numeroLinha, 'segmento', `Escreva como "${segmentoPadrao}".`, 'padronizacao', true)
        } else if (!segmentoPadrao && segmento && capitalizacaoRuim(segmento)) {
          this.registrarErro(numeroLinha, 'segmento', `Escreva como "${tituloProprio(segmento)}".`, 'padronizacao', true)
        }

        const nivel = texto('nivel')
        if (nivel && !/^[ABC]$/i.test(nivel)) {
          this.registrarErro(numeroLinha, 'nivel', 'Nível inválido. Use A, B ou C.', 'padrao')
        } else if (nivel && nivel !== nivel.toUpperCase()) {
          this.registrarErro(numeroLinha, 'nivel', 'Nível deve estar em maiúscula.', 'padronizacao', true)
        }

        // Faixa de faturamento: texto ("360 mil a 4,8 milhões") é aceito como está; número precisa ser positivo.
        const faixa = linha.faixa_faturamento
        if (faixa !== undefined && faixa !== '' && ehNumero(faixa)) {
          const valor = paraNumero(faixa)
          if (Number.isNaN(valor) || valor < 0) {
            this.registrarErro(numeroLinha, 'faixa_faturamento', 'Faturamento não pode ser negativo.', 'padrao')
          }
        }

        // Valor mensal (opcional): número positivo, no formato da planilha ("1.800", "1800,50", "R$ 1.800").
        const valorMensal = linha.valor_mensal
        if (valorMensal !== undefined && valorMensal !== '' && valorMensal !== null) {
          const numero = ehNumero(valorMensal) ? paraNumero(valorMensal) : NaN
          if (Number.isNaN(numero) || numero < 0) {
            this.registrarErro(numeroLinha, 'valor_mensal', 'Valor mensal deve ser um número positivo, como 1.800 ou 1800,50.', 'padrao')
          }
        }

        const email = texto('email')
        if (email && !REGEX_EMAIL.test(email)) {
          this.registrarErro(numeroLinha, 'email', 'E-mail incompleto. Use o formato nome@dominio.com.', 'email')
        } else if (email && email !== email.toLowerCase()) {
          this.registrarErro(numeroLinha, 'email', 'E-mail deve estar em minúsculas.', 'padronizacao', true)
        }

        const telefone = texto('telefone')
        if (telefone && ![10, 11].includes(telefone.replace(/\D/g, '').length)) {
          this.registrarErro(numeroLinha, 'telefone', 'Telefone precisa de DDD + 8 ou 9 dígitos.', 'padrao')
        }

        // Código repetido: é normal quando a planilha tem uma linha por serviço do mesmo cliente.
        // Só é erro quando as duas linhas discordam sobre o cliente (consultor, segmento, nível ou faixa).
        const codigo = texto('codigo_cliente')
        if (!codigo) return

        // Mesmo e-mail em clientes diferentes: o backend recusaria o envio inteiro (409).
        // Mesmo código com o mesmo e-mail é o mesmo cliente (uma linha por serviço), então não é erro.
        if (email && REGEX_EMAIL.test(email)) {
          const dono = emails.get(email.toLowerCase())
          if (!dono) emails.set(email.toLowerCase(), { linha: numeroLinha, codigo })
          else if (dono.codigo !== codigo) {
            this.registrarErro(numeroLinha, 'email',
              `O e-mail ${email} já aparece na linha ${dono.linha}, no cliente ${dono.codigo}. Cada cliente precisa de um e-mail diferente (ou deixe em branco).`, 'email')
          }
        }

        const dados = {
          consultor: chaveComparacao(consultor),
          segmento: chaveComparacao(segmentoPadrao || segmento),
          nivel: chaveComparacao(nivel),
          faixa_faturamento: chaveComparacao(faixa)
        }
        const anterior = vistos.get(codigo)
        if (!anterior) {
          vistos.set(codigo, { linha: numeroLinha, ...dados })
          return
        }
        const diferente = Object.keys(dados).find((campo) => dados[campo] && anterior[campo] && dados[campo] !== anterior[campo])
        if (diferente) {
          this.registrarErro(numeroLinha, 'codigo_cliente',
            `O código ${codigo} já aparece na linha ${anterior.linha} com outro ${TITULOS[diferente].toLowerCase()}. ` +
            'Corrija uma das linhas ou remova a repetida.', 'duplicado')
        }
      })

      this.validado = true
      this.salvarNoNavegador()
    },

    // Os dados mudaram (edição, correção, remoção): o que estava enviado ficou desatualizado.
    dadosMudaram() {
      this.envio = { estado: 'parado', mensagem: '', resultado: null }
      this.validarDados()
    },

    salvarNoNavegador() {
      try {
        localStorage.setItem(CHAVE_SALVA, JSON.stringify({
          arquivo: { name: this.arquivo?.name, size: this.arquivo?.size },
          dadosOriginais: this.dadosOriginais,
          dadosTratados: this.dadosTratados,
          envio: this.envio
        }))
      } catch {
        // sem espaço ou bloqueado: a tela continua funcionando, só não sobrevive ao F5
      }
    },

    // POST /api/clientes/lote: envia SÓ as linhas válidas. O backend confere de novo (Bean Validation) e o
    // Python limpa, grava e registra o envio. Linhas com o mesmo código viram um cliente só.
    // resultado = { criados, atualizados, descartados (ajustes da limpeza do Python), foraDoEnvio (linhas com erro) }
    async enviarParaBackend() {
      const linhas = this.linhasValidas
      if (!linhas.length) return
      const foraDoEnvio = this.totalLinhas - linhas.length
      this.envio = { estado: 'enviando', mensagem: '', resultado: null }
      try {
        const resultado = await uploadService.enviarLote(this.nomeArquivo, agruparPorCodigo(linhas))
        this.envio = { estado: 'enviado', mensagem: '', resultado: { ...resultado, foraDoEnvio } }
        this.salvarNoNavegador()
        this.carregarHistorico() // o envio que acabou de acontecer entra no topo da lista
      } catch (e) {
        this.envio = { estado: 'erro', mensagem: e.message, resultado: null }
      }
    },

    // GET /api/telemetria: cada planilha enviada, mais recente primeiro, com quem enviou.
    async carregarHistorico() {
      this.erroHistorico = ''
      try {
        this.historico = await uploadService.historico()
      } catch (e) {
        this.erroHistorico = e.message
      }
    },

    editarCelula(indice, campo, valor) {
      this.dadosTratados[indice][campo] = valor
      this.dadosMudaram()
    },

    // Aplica só as correções sem ambiguidade (marcadas como corrigível na validação).
    corrigirAutomaticamente() {
      for (const e of this.errosDadosPlanilha) {
        if (!e.corrigivel) continue
        const linha = this.dadosTratados[e.linha - 2]
        const valor = String(linha[e.campo]).trim().replace(/\s{2,}/g, ' ')
        if (e.tipo === 'espacos') linha[e.campo] = valor
        else if (e.campo === 'email') linha.email = valor.toLowerCase()
        else if (e.campo === 'segmento') linha.segmento = padronizarSegmento(valor) ?? tituloProprio(valor)
        else if (e.campo === 'nivel') linha.nivel = valor.toUpperCase()
        else if (e.campo === 'consultor') linha.consultor = tituloProprio(valor)
      }
      this.dadosMudaram()
    },

    removerLinha(indice) {
      this.dadosTratados.splice(indice, 1)
      this.dadosMudaram()
    },

    async exportarErros() {
      const XLSX = await carregarXLSX()
      const linhas = this.errosDadosPlanilha.map((e) => ({
        linha: e.linha,
        campo: TITULOS[e.campo] ?? e.campo,
        tipo: TIPOS_ERRO[e.tipo],
        descricao: e.mensagem
      }))
      const workbook = XLSX.utils.book_new()
      XLSX.utils.book_append_sheet(workbook, XLSX.utils.json_to_sheet(linhas), 'Erros')
      const base = this.nomeArquivo.replace(/\.[^.]+$/, '') || 'planilha'
      XLSX.writeFile(workbook, `${base}-erros.csv`, { bookType: 'csv' })
    },

    async baixarModelo() {
      const XLSX = await carregarXLSX()
      const cabecalho = [...COLUNAS_ESPERADAS, ...COLUNAS_OPCIONAIS].map((c) => TITULOS[c])
      const workbook = XLSX.utils.book_new()
      XLSX.utils.book_append_sheet(workbook, XLSX.utils.aoa_to_sheet([cabecalho]), 'Clientes')
      XLSX.writeFile(workbook, 'modelo-carteira.xlsx')
    },

    limpar() {
      this.arquivo = null
      this.dadosOriginais = []
      this.dadosTratados = []
      this.erro = ''
      this.errosDadosPlanilha = []
      this.validado = false
      this.carregando = false
      this.envio = { estado: 'parado', mensagem: '', resultado: null }
      try {
        localStorage.removeItem(CHAVE_SALVA)
      } catch {
        // ignorado: ver salvarNoNavegador
      }
    }
  }
})
