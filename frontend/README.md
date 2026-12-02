# Kairós: frontend

Aplicação web do Kairós. O consultor faz login, envia a planilha da carteira, corrige os erros que a validação aponta e acompanha clientes, contratos, sinais, previsões e cenários.

Volta para a [visão geral do projeto](../README.md).

## Stack

| Tecnologia | Versão | Para quê |
|---|---|---|
| Vue 3, Composition API (`<script setup>`) | 3.5 | Telas e componentes |
| Vite | 7 | Servidor de desenvolvimento, proxy `/api` para o backend e build |
| Pinia | 4 | Estado centralizado (uma store por domínio) |
| Vue Router | 5 | Rotas, telas carregadas sob demanda, bloqueio de telas sem login e título da aba |
| Axios | 1.x | Chamadas à API, com interceptadores para o token e para os erros (`src/services/http.js`) |
| Tailwind CSS (plugin `@tailwindcss/vite`) | 4 | Estilos, com os tokens de cor e fonte em `src/style.css` |
| Chart.js + vue-chartjs | 4.6 / 5.3 | Gráficos de linha, área e dispersão |
| SheetJS (`xlsx`) | 0.18 | Leitura de `.xlsx`, `.xls` e `.csv`; geração do modelo e do relatório de erros |
| lucide-vue-next, @fontsource, three, ogl, motion | | Ícones, fontes servidas pelo próprio app e efeitos da landing |

## URL

| Ambiente | Endereço |
|---|---|
| Produção (Render, Static Site) | https://kairos-frontend-kv2w.onrender.com |
| Desenvolvimento | http://localhost:5173 |

## O que esta camada faz

1. **Login.** `POST /api/auth/login` devolve um JWT. A sessão (token, e-mail, perfil e consultor) fica no `localStorage`, e o token vai em toda chamada no cabeçalho `Authorization: Bearer ...`. Se o token vence (8 horas) ou é inválido, a API responde 401 e o app volta para o login com o aviso "Sua sessão expirou".
2. **Criação de contas.** O botão "Criar conta" do login é aberto e cria sempre uma conta de **consultor** (`POST /api/auth/registro`: nome, e-mail e senha; o perfil não vem do navegador, o servidor fixa CONSULTOR) e já entra logado. Também dá para um consultor logado criar o acesso de outra pessoa em `/consultores` (`POST /api/auth/cadastro`, com perfil CONSULTOR ou CLIENTE). Decisão do projeto: como o cadastro é aberto, quem tem o link do site pode criar conta e ver e editar a carteira; se isso deixar de servir, o próximo passo é exigir um código de convite.
3. **Leitura e validação do `.xlsx`** (também `.xls` e `.csv`) no navegador. Cada erro aparece por linha e campo, e a correção é feita na própria tabela. Detalhes em [Validação da planilha](#validação-da-planilha).
4. **Envio das linhas válidas.** As linhas com erro bloqueante ficam fora. As linhas do mesmo cliente (uma por serviço) viram um cliente só, com os serviços juntos e o valor mensal somado, e vão em `POST /api/clientes/lote`. A tela mostra quantos clientes foram criados e atualizados, quantas linhas ficaram fora e o que a limpeza do servidor descartou.
5. **Dashboards.** Painel da carteira, ficha do cliente com briefing da conversa, Inteligência (sinais, estatística e previsões) e Cenários (simulação e Monte Carlo).
6. **Gestão de contas e cadastros de apoio.** Consultores e acessos, preços dos serviços e necessidades por segmento.

### O frontend não acessa o banco

Toda leitura e gravação passa pela API do backend (`/api/...`). O navegador não conhece a URL nem a senha do banco, nem a chave do serviço Python. Nem poderia: tudo o que vai para o navegador pode ser lido por quem usa o site, no DevTools ou no código baixado. Quem decide o que cada usuário pode ver e mudar é o backend.

### Validar no front ajuda, mas não substitui o servidor

A validação no navegador existe pela **usabilidade**. O consultor vê na hora qual célula está errada e por quê, corrige ali mesmo e não espera uma ida ao servidor a cada tentativa. A planilha não sai do computador até estar pronta para o envio.

Ela **não é segurança**. Qualquer pessoa pode chamar a API sem passar pela tela (Postman, `curl`, um script) ou alterar o JavaScript no próprio navegador. Por isso o servidor valida de novo tudo o que recebe:

- o **backend** confere o formato de cada linha com Bean Validation (código, consultor, segmento e nível obrigatórios; nível A, B ou C; e-mail válido; valores não negativos) e responde 400 com o campo errado (`clientes[3].email`);
- o **Python** limpa e confere outra vez antes de gravar, recusa um e-mail que já pertence a outro cliente (409) e descarta o que não serve, dizendo o motivo.

Exemplo: dois clientes com o mesmo e-mail são marcados na célula pela tela. Se alguém enviar direto pela API, o Python responde 409 dizendo qual cliente já tem aquele e-mail.

O mesmo vale para as telas protegidas. O guard do Vue Router só esconde as telas de quem não está logado. Quem protege os dados é o backend, que responde 401 sem token e 403 quando o perfil não pode alterar.

## Estrutura

```
frontend/
├── index.html
├── vite.config.js            # plugins (Vue, Tailwind), alias @ e proxy /api -> localhost:8080
├── package.json
├── Dockerfile, nginx.conf    # build e servidor do dist/ no compose (nginx repassa /api ao backend)
├── public/                   # planilhas de exemplo da tela de envio: exemplo-carteira.csv (com erros, para ver a validação) e exemplo-carteira-completa.xlsx (limpa, gera sinais)
├── scripts/                  # testes sem framework, rodados com node
│   ├── check-validacao.mjs   # validação e agrupamento da planilha
│   ├── check-cenarios.mjs    # contas da simulação de cenários
│   └── check-series.mjs      # junção de histórico e previsão para os gráficos
└── src/
    ├── main.js               # cria o app e registra Pinia e Router
    ├── App.vue               # casca: só o <RouterView>
    ├── style.css             # Tailwind, tokens (cores, fontes) e controles compartilhados
    ├── router/index.js       # rotas, telas sob demanda, guard de login, título da aba
    ├── services/             # chamadas HTTP, uma por domínio
    │   ├── http.js           # instância do Axios: base /api, token, erros, sessão expirada
    │   ├── authService.js
    │   ├── uploadService.js
    │   ├── painelService.js
    │   ├── clientesService.js
    │   ├── analiseService.js
    │   ├── consultoresService.js
    │   ├── precosService.js
    │   └── necessidadesService.js
    ├── Stores/               # estado de cada domínio (Pinia)
    ├── Views/                # uma tela por rota
    ├── Components/           # peças reutilizáveis (gráficos, cabeçalho, atendimento, efeitos da landing)
    └── lib/                  # código sem tela e sem HTTP
        ├── chart.js          # registra só as peças do Chart.js que os gráficos usam
        ├── series.js         # junta histórico e previsões de uma série (conta pura)
        └── cenarios.js       # simulação de cenários (conta pura)
```

## Arquitetura do código

```mermaid
flowchart LR
    V["View<br/>Views/*.vue<br/>mostra e captura ações"]
    C["Components<br/>gráficos, cabeçalho,<br/>atendimento"]
    S["Store<br/>Stores/*.js<br/>estado e regras de tela"]
    SV["Service<br/>services/*Service.js<br/>uma função por rota"]
    H["services/http.js<br/>Axios: token, erros, 401"]
    L["lib/<br/>cenarios.js, series.js<br/>contas puras"]
    A[("API /api/**<br/>backend")]

    V --> C
    V --> S
    S --> SV --> H --> A
    S --> L
    C -. "props e eventos" .-> V
```

Cada camada tem um trabalho só:

- **View** desenha a tela e chama ações da store. Não faz HTTP.
- **Store** guarda o estado do domínio (lista, filtros, carregando, erro) e decide o que pedir.
- **Service** traduz cada ação numa rota: `clientesService.detalhe(id)` é `GET /clientes/{id}/detalhe`. Não guarda estado.
- **`http.js`** é a única porta de saída. Coloca o token, devolve só o corpo da resposta, transforma o erro do backend (campo `mensagem`) num `Error` legível e, no 401, limpa a sessão e volta ao login.

Exemplo, do clique ao backend: o botão "Recalcular sinais" em `Inteligencia.vue` chama `inteligenciaStore.recalcular()`, que chama `analiseService.recalcular()`, que faz `http.post('/insights/recalcular')`. O backend repassa ao Python e devolve o resumo.

Exceção consciente: `Components/AtendimentoCliente.vue` chama o `clientesService` direto, sem store, porque o briefing e os atendimentos só existem dentro da ficha do cliente.

### Princípios aplicados

- **Separação de responsabilidades.** View desenha, store guarda estado, service fala HTTP e `lib/` faz contas. As contas de cenários e séries são funções puras, testadas sem navegador (`scripts/check-*.mjs`).
- **Componentização.** Os gráficos (`GraficoLinha`, `GraficoArea`, `GraficoXY`, `GraficoDispersao`, `GraficoCenario`) recebem os dados por props e são reaproveitados em várias telas. `AppHeader` e `FileUploadCard` também.
- **Estado centralizado.** Cada domínio tem uma store Pinia. Os filtros da lista de clientes ficam na store e continuam iguais quando o consultor volta da ficha. A sessão fica no `authStore`, que todas as telas consultam.
- **Carregamento sob demanda.** Cada tela é um arquivo separado no build. O leitor de Excel só é baixado quando alguém lê uma planilha, e o three.js da landing só quando a última seção se aproxima.
- **Acessibilidade.** Rótulos em todos os campos, foco visível, título de aba por rota, tabelas de dados para leitor de tela nos gráficos e respeito ao movimento reduzido.

### Mapa de arquivos por domínio

| Domínio | Tela | Store | Service | Componentes e lib | Endpoints |
|---|---|---|---|---|---|
| Login e sessão | `LoginPage.vue` | `authStore.js` | `authService.js` | | `POST /auth/login` |
| Envio da planilha | `Upload.vue` | `uploadStore.js` | `uploadService.js` | `FileUploadCard.vue` | `POST /clientes/lote`, `GET /telemetria` |
| Painel | `Painel.vue` | `painelStore.js`, `seriesStore.js` | `painelService.js`, `analiseService.js` | `GraficoXY`, `GraficoLinha`, `lib/series.js` | `GET /painel`, `GET /atendimentos/retornos`, `GET /fotografias/mensal`, `GET /previsoes` |
| Clientes | `Clientes.vue`, `ClienteDetalhe.vue` | `clientesStore.js` | `clientesService.js` | `AtendimentoCliente`, `GraficoArea` | `GET /clientes/resumo`, `GET /clientes/{id}/detalhe`, `GET /clientes/{id}/analise`, `GET /clientes/{id}/briefing`, `PUT`/`DELETE /clientes/{id}`, contratos e atendimentos |
| Inteligência | `Inteligencia.vue` | `inteligenciaStore.js`, `seriesStore.js` | `analiseService.js` | `GraficoLinha`, `GraficoDispersao` | `GET /insights`, `GET /analise/estatisticas`, `POST /insights/recalcular` |
| Cenários | `Cenarios.vue` | `cenariosStore.js` | `analiseService.js`, `clientesService.js` | `GraficoCenario`, `lib/cenarios.js` | `POST /cenarios/monte-carlo` |
| Contas e consultores | `Consultores.vue` | `consultoresStore.js` | `consultoresService.js`, `authService.js` | | `GET /consultores/resumo`, `POST /consultores`, `POST /auth/cadastro` |
| Preços | `Precos.vue` | `precosStore.js` | `precosService.js` | | `GET /precos`, `PUT /precos` |
| Necessidades | `Necessidades.vue` | `necessidadesStore.js` | `necessidadesService.js` | | `GET`/`POST`/`PUT`/`DELETE /necessidades` |
| Landing | `Home.vue` | | | `ProductPrototype`, `WebThreads`, `GridScan`, `TrueFocus`, `PixelCard` | |

## Validação da planilha

Tudo acontece em `src/Stores/uploadStore.js`, no navegador, antes do envio.

### Colunas

Obrigatórias: consultor responsável, código do cliente, segmento, nível, faixa de faturamento e serviços contratados. Opcionais: nome, e-mail, telefone e valor mensal.

O cabeçalho é reconhecido escrito de vários jeitos: sem acento, em maiúsculas ou com outro nome. `Código do Cliente`, `cod` e `id_cliente` viram `codigo_cliente`; `Setor` vira `segmento`; `Mensalidade` vira `valor_mensal`.

### Padronização (antes e depois)

| Campo | Antes | Depois | Regra |
|---|---|---|---|
| Segmento | `IND.`, `Industria`, `INDUSTRIA` | `Indústria` | sinônimos conhecidos (`COM.` vira Comércio, `SERV` vira Serviços) |
| Segmento fora da lista | `TECNOLOGIA` | `Tecnologia` | só a capitalização |
| Consultor | `ANA RIBEIRO`, `carla da silva` | `Ana Ribeiro`, `Carla da Silva` | nome próprio; preposições (`da`, `de`, `do`, `das`, `dos`, `e`) ficam minúsculas |
| Qualquer texto | `  Ana   Ribeiro ` | `Ana Ribeiro` | espaços no começo, no fim e repetidos |
| Nível | `b` | `B` | maiúscula; só A, B ou C |
| E-mail | `Ana@Empresa.COM` | `ana@empresa.com` | minúsculas |
| Serviços | `Link dedicado; Telefonia IP \| TV` | `["Link dedicado", "Telefonia IP", "TV"]` | separados por `;` `,` `\|` `/` ou quebra de linha, sem repetir |
| Valor mensal | `R$ 1.800`, `"900,50"` | `1800`, `900.5` | formato brasileiro; linhas do mesmo cliente somam |
| Código | `1001` (número no Excel) | `"1001"` | sempre texto |

O botão **Corrigir automaticamente** aplica só as correções sem ambiguidade (espaços, capitalização, segmento conhecido, nível, e-mail em minúsculas). As outras precisam do consultor.

### Erros que bloqueiam a linha

| Tipo | Exemplo | Como resolver |
|---|---|---|
| Campo obrigatório vazio | código, consultor, segmento ou nível em branco | preencher a célula ou remover a linha |
| E-mail inválido | `ana@empresa` | corrigir para `nome@dominio.com` |
| E-mail repetido | o mesmo e-mail em clientes de códigos diferentes | um e-mail por cliente, ou deixar em branco |
| Fora do padrão | nível `D`; telefone sem DDD; faturamento ou valor mensal negativo ou com letras | corrigir a célula |
| Código repetido com dados diferentes | código 2001 com segmento Indústria numa linha e Comércio em outra | corrigir uma das linhas ou remover a repetida |

O código repetido com os mesmos dados **não** é erro: é o formato normal da planilha, uma linha por serviço do mesmo cliente.

Uma linha com erro bloqueante não é enviada, e a tela diz quantas ficaram fora ("Enviar linhas válidas"). O consultor pode corrigir na tabela, aplicar a correção automática ou remover a linha antes de enviar. O relatório de erros pode ser baixado em CSV, e a última planilha fica salva no navegador para sobreviver a um F5.

## Como rodar

O backend precisa estar rodando (veja a [ordem no README geral](../README.md#como-rodar-localmente)).

```bash
cd frontend
npm install
npm run dev          # http://localhost:5173, com /api repassado para localhost:8080
```

### Testes

```bash
node scripts/check-validacao.mjs   # leitura, padronização, erros e agrupamento da planilha de exemplo
node scripts/check-cenarios.mjs    # contas da simulação de cenários
node scripts/check-series.mjs      # histórico + previsão no formato dos gráficos
```

Cada script imprime `ok`, ou para no primeiro `assert` que falhar.

### Build e publicação

`npm run build` gera o site em `dist/`. Em produção ele é um **Static Site do Render**, descrito no [`render.yaml`](../render.yaml) da raiz:

- build `npm ci && npm run build` com raiz em `frontend/`, publicando `dist/`;
- `VITE_API_URL=https://kairos-backend-kv2w.onrender.com/api`: o `http.js` usa esse endereço como base de todas as chamadas (ele precisa terminar em `/api`);
- regra de rewrite `/*` para `/index.html`, porque o app usa rotas sem `#` (`createWebHistory`) e um F5 em `/painel` precisa cair no app;
- no backend, `KAIROS_CORS_ORIGENS` tem o endereço do front (sem barra no fim), senão o navegador bloqueia as chamadas.

Em outra hospedagem estática, como a Vercel (Root Directory `frontend`), valem as mesmas três coisas: `VITE_API_URL`, o rewrite para o `index.html` (na Vercel, um `vercel.json` com `{ "rewrites": [{ "source": "/(.*)", "destination": "/index.html" }] }`) e o endereço novo em `KAIROS_CORS_ORIGENS`.

No `docker compose --profile app` nada disso é preciso: o nginx serve o `dist/` e repassa `/api` ao backend no mesmo endereço, sem CORS e sem `VITE_API_URL`.
