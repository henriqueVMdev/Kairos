---
version: 1
slug: "src-views-painel-vue"
primary_target: "src/Views/Painel.vue"
related_targets: ["src/Stores/painelStore.js","src/lib/api.js","src/Components/AppHeader.vue","src/Views/Upload.vue"]
---

## Scope and mode

- Surface: `/painel`, tela inicial do consultor depois do login.
- Visitor mode: Operate.
- Primary action: chegar ao cliente que pede atenção. Secundária: enviar planilha.

## Confirmed brief

- Estilo bento pedido pelo usuário (pinned).
- Blocos: Insights e anomalias; Clientes por nível; Faturamento por segmento; Contratos por status; Serviços mais contratados; Últimos envios + Enviar planilha; Maiores clientes (10).
- Dados de `GET /api/painel` (Spring Boot). Contratos e serviços de exemplo vêm do carregador `DadosExemplo`; insights vêm do pipeline em Python. Aviso visível enquanto houver dados de exemplo.
- Estados: banco vazio vira convite para enviar a primeira planilha; bloco sem dados mostra o que falta; API fora do ar mostra faixa com "Tentar de novo"; carregando mostra esqueleto no formato final.
- Lista de clientes ainda sem link (página de detalhe não existe).

## Direction contract

THESIS: o painel é um instrumento modular. Os blocos do bento são módulos de uma mesma placa, separados por linhas de 1px, não cartões soltos com sombra. Recusa a fileira de cartões de métrica gigante com número solto.

OWN-WORLD: Instrumento de Decisão do DESIGN.md. Ink, linhas translúcidas de 1px, Manrope, DM Mono para valores e contagens. Barras monocromáticas em tons de branco. Signal Blush só em anomalia e risco.

STORY: o consultor abre o painel, lê primeiro os sinais (o que pede ação e de qual cliente), depois o estado da carteira (níveis, faturamento, contratos) e sai para agir ou enviar nova planilha.

FIRST VIEWPORT: cabeçalho com navegação; título "Painel" e ação "Enviar planilha"; a placa bento com o bloco de Insights ocupando 7 de 12 colunas e duas linhas à esquerda, Clientes por nível e Faturamento por segmento empilhados à direita.

FORM: placa bento de módulos (assinatura: cada número vem com a sua distribuição desenhada ao lado, e cada sinal nomeia o cliente). seed: none (pinned) — o usuário pediu "uma pagina de dashboard e vamos fazer no estilo bento", dentro do mundo existente "Instrumento de Decisão", com os blocos confirmados no shape.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
