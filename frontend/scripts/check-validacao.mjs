// Roda a validação da store sobre a planilha de exemplo no formato da empresa:
//   node scripts/check-validacao.mjs   (imprime "ok" se tudo passar)
import assert from 'node:assert'
import { readFileSync } from 'node:fs'
import { createPinia, setActivePinia } from 'pinia'
import { useUploadStore, agruparPorCodigo, separarServicos } from '../src/Stores/uploadStore.js'

setActivePinia(createPinia())
const store = useUploadStore()
const conteudo = readFileSync(new URL('../../data-python/amostras/exemplo-carteira.csv', import.meta.url), 'utf8')
await store.lerArquivo({ name: 'exemplo-carteira.csv', text: async () => conteudo })

// Os cabeçalhos escritos "de qualquer jeito" foram reconhecidos.
assert.deepStrictEqual(store.colunas, ['consultor', 'codigo_cliente', 'segmento', 'nivel', 'faixa_faturamento', 'servicos', 'nome'])

const porTipo = Object.fromEntries(store.errosPorTipo.map((e) => [e.tipo, e.quantidade]))
assert.deepStrictEqual(porTipo, { vazio: 2, espacos: 1, duplicado: 1, email: 0, padrao: 2, padronizacao: 4 })
assert.strictEqual(store.totalLinhas, 10)
assert.strictEqual(store.registrosComErro, 7)
assert.strictEqual(store.registrosValidos, 3) // linhas 2, 7 e 8 (7 e 8 são o mesmo cliente, um serviço por linha)

// Correções automáticas: espaços, maiúsculas do consultor, "IND." -> "Indústria", "comercio" -> "Comércio", "b" -> "B".
store.corrigirAutomaticamente()
const depois = Object.fromEntries(store.errosPorTipo.map((e) => [e.tipo, e.quantidade]))
assert.strictEqual(depois.espacos, 0)
assert.strictEqual(depois.padronizacao, 0)
assert.strictEqual(store.dadosTratados[1].consultor, 'Ana Ribeiro')
assert.strictEqual(store.dadosTratados[1].segmento, 'Indústria')
assert.strictEqual(store.dadosTratados[2].segmento, 'Comércio')

// Editar a célula revalida na hora: a linha 5 ganha código.
store.editarCelula(3, 'codigo_cliente', '2004')
assert.strictEqual(store.errosPorTipo.find((e) => e.tipo === 'vazio').quantidade, 1)

// Remover a linha que repete o código 2001 com outro segmento zera os repetidos.
store.removerLinha(8)
assert.strictEqual(store.errosPorTipo.find((e) => e.tipo === 'duplicado').quantidade, 0)
assert.strictEqual(store.totalLinhas, 9)

// Envio: linhas com o mesmo código viram um cliente só, com os serviços somados; faixa em texto continua texto.
const clientes = agruparPorCodigo(store.dadosTratados)
const c1006 = clientes.find((c) => c.codigo === '2006')
assert.deepStrictEqual(c1006.servicos, ['Link dedicado', 'Firewall gerenciado'])
assert.strictEqual(c1006.faixaFaturamento, 'Acima de 30 milhões')
assert.strictEqual(c1006.faturamento, null)
assert.deepStrictEqual(clientes.find((c) => c.codigo === '2001').servicos, ['Link dedicado', 'Telefonia IP'])
assert.strictEqual(clientes.length, 8)
assert.deepStrictEqual(separarServicos('Link | TV ;  Wi-Fi corporativo'), ['Link', 'TV', 'Wi-Fi corporativo'])

// Coluna opcional "Valor mensal": número brasileiro em CSV ("1.800", "900,50"), somado por cliente.
// (Antes, o CSV era lido no formato americano: "1.800" virava 1,8.)
setActivePinia(createPinia())
const comValor = useUploadStore()
await comValor.lerArquivo({ name: 'valor.csv', text: async () =>
  'Código,Consultor,Segmento,Nível,Faixa de faturamento,Serviços,Valor mensal\n' +
  '1,Ana,Indústria,A,Até 360 mil,Link,1.800\n1,Ana,Indústria,A,Até 360 mil,Firewall,"900,50"\n' +
  '2,Ana,Indústria,B,Até 360 mil,Link,abc\n3,Ana,Comércio,C,Até 360 mil,Link,\n' })
assert.deepStrictEqual(comValor.errosDadosPlanilha.filter((e) => e.campo === 'valor_mensal').map((e) => e.linha), [4])
const agrupados = agruparPorCodigo(comValor.dadosTratados)
assert.strictEqual(agrupados.find((c) => c.codigo === '1').valorMensal, 2700.5)
assert.strictEqual(agrupados.find((c) => c.codigo === '3').valorMensal, null)

// E-mail repetido: em outro cliente é erro (o banco recusaria); no mesmo cliente (uma linha por serviço), não.
setActivePinia(createPinia())
const comEmail = useUploadStore()
await comEmail.lerArquivo({ name: 'email.csv', text: async () =>
  'Código,Consultor,Segmento,Nível,Faixa de faturamento,Serviços,E-mail\n' +
  '1,Ana,Indústria,A,Até 360 mil,Link,ti@a.com\n1,Ana,Indústria,A,Até 360 mil,Firewall,ti@a.com\n' +
  '2,Ana,Indústria,B,Até 360 mil,Link,ti@a.com\n' })
assert.deepStrictEqual(comEmail.errosDadosPlanilha.filter((e) => e.campo === 'email').map((e) => e.linha), [4])

console.log('ok')
