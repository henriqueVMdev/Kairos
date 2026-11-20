# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

- **Consultor (usuário principal):** atende uma carteira de clientes. Sobe planilhas de clientes, corrige os erros que a validação aponta, acompanha contratos e serviços e lê os insights de cada cliente para decidir o próximo passo do atendimento.
- **Cliente (secundário):** só consulta. Vê gráficos e métricas sobre a própria conta; não sobe planilhas nem edita dados.

Os papéis existem no backend como `Role { CLIENTE, CONSULTOR }`.

## Product Purpose

O Kairos transforma os dados brutos da carteira de um consultor (planilhas de clientes, contratos e serviços) em dados limpos e em sinais claros: insights, anomalias e cenários que mostram onde agir. O sucesso é o consultor sair de uma planilha bagunçada e chegar a uma decisão sobre o cliente sem precisar tratar os dados à mão.

## Positioning

O Kairos junta, num mesmo fluxo, a validação dos dados de entrada e a análise sobre eles. O insight só existe depois que a planilha foi validada e limpa, e cada insight fica ligado a um cliente e a um contrato específicos, em vez de aparecer como um número solto num painel.

## Operating Context

- Projeto Integrador do SENAI, com fluxo funcional de ponta a ponta e apresentação para uma banca.
- Fluxo central: login, depois upload da planilha (CSV/Excel), validação com relatório de erros, armazenamento no banco e geração de insights pelo pipeline em Python.
- Cada upload fica registrado como telemetria do consultor (arquivo, data, registros processados, status).
- A planilha da empresa traz, por cliente: consultor responsável, código interno, segmento, nível (A/B/C), faixa de faturamento (texto, ex.: "360 mil a 4,8 milhões") e serviços contratados. Nome, e-mail e telefone são opcionais. O código identifica o cliente; o mesmo cliente pode ocupar várias linhas (uma por serviço). Formato inferido do AGENTS.md, ainda não confirmado com a planilha real. Exemplo em `../data-python/amostras/exemplo-carteira.csv`.

## Capabilities and Constraints

Compromissos confirmados do produto:

- Validação de planilhas: campos obrigatórios vazios, espaços desnecessários, registros duplicados, e-mails inválidos e textos fora do padrão. O relatório aparece na própria tela de upload (`/upload`), com linha, campo e descrição de cada erro.
- Insights por cliente, gerados pelo pipeline em `../data-python/` e ligados a cliente e contrato.
- Gestão da carteira: clientes, contratos, serviços e o consultor responsável.
- Detecção de anomalias e simulação de cenários.

Estado atual da implementação:

- Frontend em Vue 3 com Pinia e Vue Router. Rotas: `/` (landing), `/login`, `/upload`, `/painel` (tela inicial do consultor), `/clientes` (lista) e `/clientes/:id` (detalhe: editar cliente, contratos, serviços, recalcular sinais).
- Backend em Spring Boot (`../backend/`) com API em `/api/**` (painel, clientes, contratos, insights). Banco: PostgreSQL na Azure via `.env`, com H2 local de reserva. Spring Security com autenticação JWT em construção; `/api/**` está liberado provisoriamente.
- Pipeline em Python (`../data-python/main.py`) gera insights por regras (anomalia de faturamento, contrato pendente antigo, nível A sem contrato ativo, nível C com faturamento alto) e grava pela API.
- Contratos e serviços são criados no detalhe do cliente. Quando o banco está vazio, o backend popula dados de exemplo (e-mail `@exemplo.kairos`).
- O botão "Recalcular sinais" faz o backend rodar o pipeline em Python (`kairos.pipeline` no `application.yaml`); exige Python no mesmo servidor do backend.
- Excluir clientes, contratos ou serviços ainda não existe.
- O login do frontend (`src/Stores/authStore.js`) ainda aceita qualquer usuário e senha preenchidos. A integração com o backend está pendente, e até lá a interface deve deixar claro que o acesso é demonstrativo.
- Detecção de anomalias existe no pipeline em Python. Simulação de cenários ainda não existe no código; nenhuma tela deve exibir cenários como se fossem reais.

## Brand Commitments

- Nome do produto: Kairos.
- Idioma da interface: português do Brasil.
- Símbolo e assinatura visual existentes em `src/Components/KairosMark.vue`.

## Evidence on Hand

- Landing page e protótipo interativo em `src/App.vue` e `src/Views/Home.vue`.
- Planilha de exemplo em `../data-python/amostras/exemplo-clientes.csv` e relatório de validação em `../data-python/amostras/Relatorio-Validacao-Planilha.docx`.
- Não há depoimentos, clientes reais, métricas de uso nem provedores OAuth. Nenhum trabalho futuro deve inventá-los.

## Product Principles

- Dado validado antes de dado analisado: nenhum insight sai de uma planilha que ainda tem erros pendentes.
- Todo sinal aponta para alguém: insight, anomalia e cenário sempre ligados a um cliente ou contrato.
- O erro é instrução: cada problema na planilha diz onde está e como corrigir.
- Separar o que é real do que é demonstrativo, sempre de forma visível.

## Accessibility & Inclusion

As superfícies web devem manter navegação por teclado, rótulos explícitos, feedback de formulário compreensível e respeito às preferências de movimento reduzido.
