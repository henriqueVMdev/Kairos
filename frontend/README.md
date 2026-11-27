# Kairós: frontend

Aplicação web do Kairós. O consultor faz login, envia a planilha da carteira, corrige os erros que a validação aponta e acompanha clientes, contratos, sinais, previsões e cenários.

Volta para a [visão geral do projeto](../README.md).

## Stack

| Tecnologia | Versão | Para quê |
|---|---|---|
| Vue 3, Composition API (`<script setup>`) | 3.5 | Telas e componentes |
| Vite | 7 | Servidor de desenvolvimento, proxy para a API e build |
| Pinia | 4 | Estado centralizado (stores) |
| Vue Router | 5 | Rotas, carregamento das telas sob demanda e bloqueio de telas sem login |
| Tailwind CSS (plugin `@tailwindcss/vite`) | 4 | Estilos, com os tokens de cor e fonte em `src/style.css` |
| Chart.js + vue-chartjs | 4.6 / 5.3 | Gráficos de linha, área e dispersão |
| SheetJS (`xlsx`) | 0.18 | Leitura de `.xlsx`, `.xls` e `.csv` e geração do modelo e do relatório de erros |
| `fetch` nativo do navegador | | Chamadas à API (`src/lib/api.js`) |
| lucide-vue-next, @fontsource, three, ogl | | Ícones, fontes servidas pelo próprio app e efeitos da landing |

### Diferenças em relação à stack de referência

| Referência | Kairós | Por quê |
|---|---|---|
| Axios | `fetch` nativo, num arquivo só (`src/lib/api.js`) | O app só precisa de JSON, token no cabeçalho e tratamento de 401/403. São cerca de 60 linhas, sem dependência a mais. |
| Cadastro aberto na tela de login | Acessos criados por um consultor em `/consultores` | Cadastro aberto deixaria qualquer pessoa ver a carteira da empresa. O botão "Criar conta" do login explica isso. |

## URL

| Ambiente | Endereço |
|---|---|
| Produção | ainda não publicado |
| Desenvolvimento | http://localhost:5173 |

## O que esta camada faz

1. **Login.** `POST /api/auth/login` devolve um JWT, que fica no `localStorage` e vai em toda chamada (`Authorization: Bearer ...`). Token vencido (8 horas) ou inválido: a API responde 401 e o app volta para o login com o aviso "Sua sessão expirou".
2. **Leitura e validação da planilha** (`.xlsx`, `.xls` ou `.csv`), com cada erro apontado por linha e campo, e correção na própria tela. Detalhes em [Validação da planilha](#validação-da-planilha).
3. **Envio do lote.** As linhas do mesmo cliente (uma por serviço) viram um cliente só, com os serviços somados, e vão em `POST /api/clientes/lote`.
4. **Painéis e análises.** Painel da carteira, ficha do cliente com briefing da conversa, Inteligência (sinais e previsões) e Cenários.
5. **Gestão de contas.** Em `/consultores`, um consultor cria o acesso de outro consultor (`POST /api/auth/cadastro`).

### O frontend não acessa o banco

Toda leitura e gravação passa pela API (`/api/...`). O navegador não conhece a URL nem a senha do banco, e não conseguiria ter: tudo que vai para o navegador pode ser lido por quem usa o site.

### Validar no front ajuda, mas não substitui o servidor

A validação no navegador existe para a **usabilidade**: o consultor vê na hora qual célula está errada e por quê, corrige ali mesmo e não espera o servidor responder a cada tentativa. Ela **não é segurança**: qualquer pessoa pode chamar a API sem passar pela tela (Postman, script, outro site). Por isso o backend valida de novo tudo o que recebe (campos obrigatórios, e-mail único, nível A/B/C, perfil de acesso) e responde 400, 403 ou 409 quando algo não passa. Exemplo: dois clientes com o mesmo e-mail são marcados na célula pela tela, e mesmo que alguém envie direto pela API, o backend responde 409 dizendo qual cliente já tem aquele e-mail.

## Estrutura

```
frontend/
├── index.html
├── vite.config.js            # plugins (Vue, Tailwind) e proxy /api -> localhost:8080
├── package.json
├── public/                   # planilhas de exemplo baixáveis pela tela de envio
├── scripts/                  # testes sem framework, rodados com node
│   ├── check-validacao.mjs   # validação e agrupamento da planilha
│   ├── check-cenarios.mjs    # contas da simulação de cenários
│   └── check-series.mjs      # junção de histórico e previsão para os gráficos
└── src/
    ├── main.js               # cria o app, registra Pinia e Router
    ├── App.vue               # casca: só o <RouterView>
    ├── style.css             # Tailwind, tokens (cores, fontes) e controles compartilhados
    ├── router/index.js       # rotas, telas sob demanda, guarda de login, título da aba
    ├── lib/                  # código sem tela
    │   ├── api.js            # única porta para a API: token, erros, sessão expirada
    │   ├── chart.js          # registra só as peças do Chart.js que os gráficos usam
    │   ├── series.js         # junta histórico e previsões de uma série (conta pura)
    │   └── cenarios.js       # simulação de cenários (conta pura)
    ├── Stores/               # estado de cada domínio (Pinia)
    ├── Views/                # uma tela por rota
    └── Components/           # peças reutilizáveis (gráficos, cabeçalho, efeitos da landing)
```

## Arquitetura do código

```mermaid
flowchart LR
    V["View (Views/*.vue)<br/>mostra e captura ações"]
    C["Components<br/>gráficos, cabeçalho, atendimento"]
    S["Store (Stores/*.js)<br/>estado, regras de tela, chamadas"]
    L["lib/api.js<br/>token, erros, sessão"]
    P["lib/cenarios.js, lib/series.js<br/>contas puras"]
    A[("API /api/**<br/>backend")]

    V --> C
    V --> S
    S --> L --> A
    S --> P
    C -. "props e eventos" .-> V
```

O papel de "Service" do modelo View → Store → Service → API é do `lib/api.js`: ele monta a requisição, coloca o token, transforma as respostas de erro em mensagens legíveis e trata a sessão vencida. As stores chamam `api('/clientes/resumo')` e não sabem nada de HTTP.

Exceção consciente: `Components/AtendimentoCliente.vue` chama o `api()` direto, sem store, porque o briefing e os atendimentos só existem dentro da ficha do cliente.

### Princípios aplicados

- **Separação de responsabilidades.** View desenha; store guarda estado e chama a API; `lib/` faz HTTP e contas. As contas de cenários e séries são funções puras, testadas sem navegador (`scripts/check-*.mjs`).
- **Componentização.** Gráficos (`GraficoLinha`, `GraficoArea`, `GraficoXY`, `GraficoDispersao`, `GraficoCenario`) recebem dados por props e são usados em várias telas.
- **Estado centralizado.** Cada domínio tem uma store Pinia. Os filtros da lista de clientes ficam na store, então continuam iguais quando o consultor volta da ficha.
- **Carregamento sob demanda.** Cada tela é um arquivo separado no build. O leitor de Excel só é baixado quando alguém lê uma planilha, e o three.js da landing só quando a última seção se aproxima.
- **Acessibilidade.** Rótulos em todos os campos, foco visível, títulos de aba por rota, tabelas de dados para leitor de tela nos gráficos de barras e respeito ao movimento reduzido.

### Mapa de arquivos por domínio

| Domínio | Tela | Store | Componentes e lib | Endpoints principais |
|---|---|---|---|---|
| Login e sessão | `LoginPage.vue` | `authStore.js` | `lib/api.js` | `POST /auth/login` |
| Envio da planilha | `Upload.vue` | `uploadStore.js` | `FileUploadCard.vue` | `POST /clientes/lote`, `GET /telemetria` |
| Painel | `Painel.vue` | `painelStore.js`, `seriesStore.js` | `GraficoXY`, `GraficoLinha`, `lib/series.js` | `GET /painel`, `GET /atendimentos/retornos`, `GET /fotografias/mensal`, `GET /previsoes` |
| Clientes | `Clientes.vue`, `ClienteDetalhe.vue` | `clientesStore.js` | `AtendimentoCliente`, `GraficoArea` | `GET /clientes/resumo`, `GET /clientes/{id}/detalhe`, `GET /clientes/{id}/analise`, `GET /clientes/{id}/briefing` |
| Inteligência | `Inteligencia.vue` | `inteligenciaStore.js`, `seriesStore.js` | `GraficoLinha`, `GraficoDispersao` | `GET /insights`, `POST /insights/recalcular` |
| Cenários | `Cenarios.vue` | `cenariosStore.js` | `GraficoCenario`, `lib/cenarios.js` | `POST /cenarios/monte-carlo` |
| Contas e consultores | `Consultores.vue` | `consultoresStore.js` | | `GET /consultores/resumo`, `POST /auth/cadastro` |
| Preços | `Precos.vue` | `precosStore.js` | | `GET /precos`, `PUT /precos` |
| Necessidades | `Necessidades.vue` | `necessidadesStore.js` | | `GET/POST/PUT/DELETE /necessidades` |
| Landing | `Home.vue` | | `ProductPrototype`, `WebThreads`, `GridScan`, `TrueFocus` | |

## Validação da planilha

Tudo acontece em `src/Stores/uploadStore.js`, no navegador, antes do envio.

### Colunas

Obrigatórias: consultor responsável, código do cliente, segmento, nível, faixa de faturamento e serviços contratados. Opcionais: nome, e-mail, telefone e valor mensal. O cabeçalho é reconhecido escrito de vários jeitos: sem acento, maiúsculo ou com outro nome (`Código do Cliente`, `cod`, `id_cliente` viram `codigo_cliente`; `Setor` vira `segmento`; `Mensalidade` vira `valor_mensal`).

### Padronização (antes e depois)

| Campo | Antes | Depois | Regra |
|---|---|---|---|
| Segmento | `IND.`, `Industria`, `INDUSTRIA` | `Indústria` | sinônimos conhecidos (`COM.` → Comércio, `SERV` → Serviços) |
| Segmento fora da lista | `TECNOLOGIA` | `Tecnologia` | só a capitalização |
| Consultor | `ANA RIBEIRO`, `carla da silva` | `Ana Ribeiro`, `Carla da Silva` | nome próprio; preposições (`da`, `de`, `do`, `das`, `dos`, `e`) ficam minúsculas |
| Qualquer texto | `  Ana   Ribeiro ` | `Ana Ribeiro` | espaços no começo, no fim e repetidos |
| Nível | `b` | `B` | maiúscula; só A, B ou C |
| E-mail | `Ana@Empresa.COM` | `ana@empresa.com` | minúsculas |
| Serviços | `Link dedicado; Telefonia IP \| TV` | `["Link dedicado", "Telefonia IP", "TV"]` | separados por `;` `,` `\|` `/` ou quebra de linha, sem repetir |
| Valor mensal | `R$ 1.800`, `"900,50"` | `1800`, `900.5` | formato brasileiro; linhas do mesmo cliente somam |
| Código | `1001` (número no Excel) | `"1001"` | sempre texto |

O botão **Corrigir automaticamente** aplica só as correções sem ambiguidade (espaços, capitalização, segmento conhecido, nível, e-mail). As outras precisam do consultor.

### Erros que bloqueiam o envio

| Tipo | Exemplo | Como resolver |
|---|---|---|
| Campo obrigatório vazio | código, consultor, segmento ou nível em branco | preencher a célula ou remover a linha |
| E-mail inválido | `ana@empresa` | corrigir para `nome@dominio.com` |
| E-mail repetido | o mesmo e-mail em clientes de códigos diferentes | um e-mail por cliente, ou deixar em branco |
| Fora do padrão | nível `D`; telefone sem DDD; faturamento ou valor mensal negativo ou com letras | corrigir a célula |
| Código repetido com dados diferentes | código 2001 com segmento Indústria numa linha e Comércio em outra | corrigir uma das linhas ou remover a repetida |

O código repetido com os mesmos dados **não** é erro: é o formato normal da planilha, uma linha por serviço do mesmo cliente.

O envio só é liberado com zero erros: nada é descartado em silêncio. O consultor corrige na tabela, aplica a correção automática ou remove a linha. O relatório de erros pode ser baixado em CSV, e a última planilha fica salva no navegador para sobreviver a um F5.

## Como rodar

```bash
cd frontend
npm install
npm run dev          # http://localhost:5173, com /api repassado para localhost:8080
```

O backend precisa estar rodando (veja [backend/README.md](../backend/README.md)).

### Testes

```bash
node scripts/check-validacao.mjs   # leitura, padronização, erros e agrupamento da planilha de exemplo
node scripts/check-cenarios.mjs    # contas da simulação de cenários
node scripts/check-series.mjs      # histórico + previsão no formato dos gráficos
```

Cada script imprime `ok` ou para no primeiro `assert` que falhar.

### Build e publicação

```bash
VITE_API_URL=https://endereco-da-api/api npm run build   # gera dist/
```

- `VITE_API_URL` precisa terminar em `/api`: o `api.js` junta esse endereço com o caminho de cada chamada (`/auth/login`, `/clientes/resumo`...).
- Coloque o endereço do front publicado em `KAIROS_CORS_ORIGENS` no `backend/.env`, senão o navegador bloqueia as chamadas.
- O app usa rotas sem `#` (`createWebHistory`). O servidor que hospedar o `dist/` precisa devolver o `index.html` para qualquer caminho desconhecido (na Vercel, uma regra de rewrite para `/index.html`).
