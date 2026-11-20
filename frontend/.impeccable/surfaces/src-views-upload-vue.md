---
version: 1
slug: "src-views-upload-vue"
primary_target: "src/Views/Upload.vue"
related_targets: ["src/Stores/uploadStore.js","src/Components/FileUploadCard.vue","scripts/check-validacao.mjs"]
---

## Scope and mode

- Surface: `/upload`
- Visitor mode: Operate
- Audience: consultor com uma planilha de clientes (CSV/XLSX), possivelmente suja.
- Primary action: chegar a zero erros e enviar. Ler o relatório sozinho é um fim válido.

## Confirmed brief

- Uma planilha por vez; enviar outra substitui a atual.
- Correção na tabela (Enter/duplo clique, Esc cancela, revalida na hora), correções automáticas explícitas, exportação da lista de erros em CSV, envio liberado só com zero erros e marcado como integração pendente.
- Erros de arquivo (formato, leitura, vazia, colunas faltando) separados de erros nos dados.
- 1 a ~2.000 linhas; tabela paginada; abre filtrada em "só linhas com erro".
- `scripts/check-validacao.mjs` passa (vazio 2, espacos 1, duplicado 1, email 1, padrao 5, padronizacao 4).
- Duplicado = mesmo e-mail ou mesmo nome normalizado.
- Fora: backend/, data-python/, histórico de uploads, várias planilhas.

## Direction contract

THESIS: a planilha é o relatório. O erro aparece na célula onde ele está, não numa segunda tabela que o consultor precisa cruzar com a primeira. Recusa o painel de cartões de métricas mais tabela de detalhes mais prévia.

OWN-WORLD: Instrumento de Decisão do DESIGN.md. Ink, linhas de 1px translúcidas, Manrope funcional, DM Mono só para endereços de célula, contagens e valores. Signal Blush é a única cor de estado e só marca erro.

STORY: o consultor solta o arquivo, vê em uma linha quantos registros estão prontos, filtra pelo tipo de erro, corrige no lugar e vê a contagem cair até zero.

FIRST VIEWPORT: sem arquivo, a área de soltar domina e lista as colunas esperadas. Com arquivo: barra do arquivo, faixa de contagem, filtros por tipo, barra de inspeção (endereço da célula, valor, mensagem) e a tabela. A barra de envio fica fixa no rodapé.

FORM: grade de planilha com barra de inspeção (assinatura: a barra segue a célula ativa e mostra endereço, valor e mensagem; corrigir apaga o Blush com transição curta e a contagem cai). seed: none (pinned) — extensão do mundo existente "Instrumento de Decisão" (DESIGN.md), com o brief confirmado pelo usuário: "Corrigir na tabela", "Baixar os erros", "Enviar ao Kairos" liberado só com zero erros, "Uma por vez".

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
