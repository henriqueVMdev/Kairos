---
version: 1
slug: "src-views-clientedetalhe-vue"
primary_target: "src/Views/ClienteDetalhe.vue"
related_targets: ["src/Views/Clientes.vue","src/Stores/clientesStore.js","src/Views/Painel.vue","src/Components/AppHeader.vue"]
---

## Scope and mode

- Surfaces: `/clientes/:id` (detalhe) e `/clientes` (lista).
- Visitor mode: Operate.
- Primary action: resolver o sinal que trouxe o consultor (mudar status do contrato, reclassificar, registrar serviço) e recalcular os sinais.

## Confirmed brief

- Ações: editar cliente (cabeçalho vira formulário, sem modal), mudar status do contrato (seletor no contrato, salva na hora), novo contrato, adicionar serviço, recalcular sinais (backend roda o pipeline em Python).
- Lista `/clientes`: busca por nome, filtros de nível e segmento, ordenação, paginação de 25, linha leva ao detalhe; link no menu.
- Painel: maiores clientes e sinais levam ao detalhe.
- Fora: excluir cliente, contrato ou serviço.
- Estados: não encontrado, carregando, erro de formulário no campo, sem contratos, sem sinais com data da última análise, segmento com menos de 4 clientes.

## Direction contract

THESIS: o cliente em contexto. Cada número aparece ao lado da sua referência; recusa a ficha cadastral isolada com campos soltos.

OWN-WORLD: Instrumento de Decisão do DESIGN.md, mesma placa de módulos com linhas de 1px do Painel. Ink, Manrope, DM Mono para valores, Signal Blush só em anomalia e risco.

STORY: o consultor chega por um sinal, vê onde o cliente está no segmento, encontra o contrato que gerou o sinal, age nele no lugar e recalcula.

FIRST VIEWPORT: cabeçalho com nome, segmento, nível, faturamento, contato e Editar; abaixo, Sinais (5 col.) ao lado de Posição no segmento (7 col.) com a faixa de pontos; contratos começam logo abaixo.

FORM: placa de módulos com faixa de posição (assinatura: todos os clientes do segmento como pontos, este em destaque e a mediana marcada com o valor; o sinal de um contrato aparece embaixo do próprio contrato). seed: none (pinned) — extensão do mundo existente e da placa do Painel; o brief aprovado pelo usuário com "ok pode seguir" fixa a experiência: "Tese do detalhe: o cliente em contexto", "uma faixa com todos os clientes do mesmo segmento como pontos, com este cliente destacado e a mediana marcada" e "Sinais deste cliente (5 col.) · Posição no segmento (7 col.)".

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
