# Kairós (CTI Insights)

Projeto Integrador do SENAI (Análise e Desenvolvimento de Sistemas, 2026/02), feito com uma empresa parceira do setor de telecomunicações.

A empresa mantém a carteira comercial em planilhas Excel preenchidas à mão por pessoas diferentes. O mesmo dado aparece escrito de vários jeitos (`IND.`, `Industria`, `INDUSTRIA`), com campos em branco e capitalização misturada. O Kairós valida e padroniza essas planilhas, guarda a carteira num banco PostgreSQL e transforma esses dados em informação gerencial: concentração por segmento e nível, contratos, sinais de risco e oportunidade por cliente, estatística da carteira, previsões de receita, simulação de cenários e o roteiro do próximo atendimento de cada cliente.

## Camadas e pastas

| Pasta | Camada | Papel | Documentação |
|---|---|---|---|
| [`frontend/`](frontend/) | Interface: Vue 3 | Telas, leitura e validação da planilha no navegador, envio das linhas válidas, painéis e gestão de contas. Fala só com o backend. | [frontend/README.md](frontend/README.md) |
| [`backend/`](backend/) | API: Java 21 e Spring Boot 3.5 | Login com JWT, permissões, validação no servidor e repasse ao Python. Lê todas as tabelas, mas só grava a de usuários. | [backend/README.md](backend/README.md) |
| [`data-python/`](data-python/) | Ciência de dados: Python e FastAPI | Limpa e grava a carteira, calcula estatísticas, previsões, os 11 sinais e o Monte Carlo. É a pasta que o enunciado chama de `analytics-python/`. | [data-python/README.md](data-python/README.md) |
| `data-python/amostras/` | Dados de exemplo | Planilhas no formato da carteira para testar o envio: uma limpa, uma com erros e três para gerar sinais e encher o painel (`carteira-industria-comercio`, `carteira-servicos-tecnologia` e `atualizacao-clientes`, para enviar nessa ordem). | [data-python/amostras/README.md](data-python/amostras/README.md) |
| `compose.yaml` | Infraestrutura | Sobe o PostgreSQL em desenvolvimento, ou a aplicação inteira no servidor. | |
| `render.yaml` | Infraestrutura | Blueprint do Render: banco, Python, backend e frontend em produção. | [Publicação no Render](#publicação-no-render) |
| `.github/workflows/` | Infraestrutura | `manter-acordado.yml`: acessa o Python e o backend a cada 14 minutos para o plano gratuito não dormir. | |

## Arquitetura

```mermaid
flowchart LR
    U([Consultor no navegador])

    subgraph FE["frontend/ · Vue 3 + Vite"]
        V["Views → Stores → Services<br/>Axios em services/http.js"]
    end

    subgraph BE["backend/ · Spring Boot"]
        SEC["JwtFiltro + SecurityConfig<br/>token e perfil"]
        CT["Controllers /api/**<br/>@Valid nos DTOs"]
        SV[Services]
        RP["Repositories JPA<br/>leitura + usuarios"]
        PC[PythonCliente]
    end

    subgraph PY["data-python/ · FastAPI"]
        API["api.py<br/>X-Chave-Servico"]
        PL["limpeza · carteira · analise<br/>previsao · insights · monte_carlo"]
        BD["banco.py<br/>SQLAlchemy + psycopg"]
    end

    DB[("PostgreSQL<br/>Render ou compose.yaml")]

    U --> V
    V -- "HTTPS + JSON<br/>Authorization: Bearer JWT" --> SEC --> CT --> SV
    SV --> RP
    SV --> PC
    PC -- "HTTP + JSON<br/>X-Chave-Servico" --> API --> PL --> BD
    RP -- "JDBC: lê tudo,<br/>grava só usuarios" --> DB
    BD -- "cria as tabelas e grava<br/>clientes, contratos, sinais..." --> DB
```

Quatro regras definem a arquitetura:

1. **O navegador só fala com o backend.** O frontend não conhece o banco nem o Python. Ele chama a API em `/api/**` com o token.
2. **Cada tabela tem um dono.** O backend grava só a tabela `usuarios`. O Python cria e grava as tabelas analíticas (clientes, contratos, serviços, consultores, sinais, previsões, fotografias, atendimentos, preços, necessidades e envios). O backend lê essas tabelas com JPA em modo somente leitura (`@Immutable` e repositórios sem `save()`).
3. **Nunca confie no cliente.** O frontend valida a planilha para o consultor corrigir na hora. Depois o backend valida o formato de novo (Bean Validation), e o Python limpa e confere outra vez antes de gravar.
4. **O Python só aceita o backend.** Toda rota de dados do FastAPI exige o cabeçalho `X-Chave-Servico` com a chave `KAIROS_PYTHON_CHAVE`, que só o backend conhece. Login e perfil já foram conferidos pelo backend antes da chamada.

### Fluxo principal: da planilha ao sinal

```mermaid
sequenceDiagram
    actor C as Consultor
    participant F as Frontend
    participant B as Backend
    participant P as Python
    participant D as PostgreSQL

    C->>F: escolhe a planilha (.xlsx, .xls ou .csv)
    F->>F: lê, padroniza e aponta os erros por célula
    C->>F: corrige ou remove as linhas com erro e envia
    F->>B: POST /api/clientes/lote (JWT, só linhas válidas)
    B->>B: confere token e perfil CONSULTOR, @Valid em cada linha
    B->>D: descobre o consultor de quem enviou (tabela usuarios)
    B->>P: POST /clientes/lote (X-Chave-Servico)
    P->>P: limpeza.py: normaliza, junta linhas do mesmo código, descarta o inválido
    P->>D: grava clientes, serviços, contratos e o envio (uma transação)
    P-->>B: { criados, atualizados, descartados }
    B-->>F: mesma resposta
    P->>D: em segundo plano: fotografia, previsões e 11 regras de sinais
    F->>B: GET /api/painel, /api/insights, /api/previsoes
    B->>D: lê as tabelas
    B-->>F: carteira, sinais e previsões
```

## URLs

| Serviço | Produção (Render) | Local |
|---|---|---|
| Frontend | https://kairos-frontend-kv2w.onrender.com | http://localhost:5173 |
| Backend (API) | https://kairos-backend-kv2w.onrender.com/api | http://localhost:8080/api |
| Python: health check | https://kairos-python-kv2w.onrender.com/health | http://localhost:8000/health |
| Python: documentação | https://kairos-python-kv2w.onrender.com/docs e [/redoc](https://kairos-python-kv2w.onrender.com/redoc) | http://localhost:8000/docs e http://localhost:8000/redoc |
| Banco | PostgreSQL gerenciado do Render (`kairos-db`), ligado aos serviços pelo `render.yaml` | `localhost:5432`, banco `kairos` (compose.yaml) |

Todos os serviços estão no plano gratuito do Render, que desliga um serviço depois de 15 minutos sem acesso. O primeiro acesso depois disso demora até um minuto. Em horário comercial (segunda a sexta, 8h às 20h de Brasília), o workflow `manter-acordado.yml` evita a espera.

## Como rodar localmente

Pré-requisitos: Docker (para o PostgreSQL), Python 3.10 ou mais novo, Java 21 e Node 22.

A ordem importa:

1. **Banco e Python primeiro.** O Python cria as tabelas.
2. **Depois o backend.** Ele sobe com `ddl-auto: validate`: confere se as tabelas que o Python criou batem com as entidades Java, e não sobe se faltar alguma coisa.
3. **Por último o frontend.** Ele precisa do backend para o login.

### 0. Segredos (uma vez)

Crie `backend/.env`. O Python também lê esse arquivo, então os dois usam o mesmo banco e a mesma chave sem repetir nada:

```properties
# Chave que assina os tokens JWT. Mínimo de 32 caracteres. Gerar: openssl rand -base64 48
JWT_SECRET=troque-por-um-texto-aleatorio-com-32-ou-mais-caracteres

# Chave que o backend manda ao Python no cabeçalho X-Chave-Servico. Gerar: openssl rand -hex 32
KAIROS_PYTHON_CHAVE=troque-por-outra-chave-aleatoria

# Primeiro usuário (CONSULTOR), criado quando a tabela de usuários está vazia. Senha com 8 ou mais caracteres.
KAIROS_USUARIO_EMAIL=consultor@kairos.local
KAIROS_USUARIO_SENHA=uma-senha-forte

# Opcional. Sem DB_URL, os dois usam o PostgreSQL do compose.yaml (localhost:5432, usuário e senha kairos).
# DB_URL=jdbc:postgresql://SERVIDOR:5432/kairos?sslmode=require
# DB_USER=...
# DB_PASSWORD=...
```

O `.env` está no `.gitignore` e nunca vai para o GitHub.

### 1. Banco e Python (porta 8000)

```bash
docker compose up -d                 # na raiz: PostgreSQL 17 em localhost:5432

cd data-python
python -m venv .venv
.venv/bin/pip install -r requirements.txt     # Windows: .venv\Scripts\pip install -r requirements.txt
.venv/bin/python api.py                       # Windows: .venv\Scripts\python api.py
```

Na primeira subida o Python cria as tabelas e a referência de necessidades e preços. O painel começa vazio: os clientes só aparecem depois que a planilha é enviada (ou que um consultor cadastra um cliente). Para uma demonstração com clientes, contratos e 27 meses de histórico inventados, suba com `KAIROS_DADOS_EXEMPLO=true`. Confira em http://localhost:8000/health a resposta `{"status": "ok", "banco": "ok"}`.

### 2. Backend (porta 8080)

Em outro terminal:

```bash
cd backend
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

### 3. Frontend (porta 5173)

Em outro terminal:

```bash
cd frontend
npm install
npm run dev
```

Abra http://localhost:5173 e entre com o e-mail e a senha do `backend/.env`. Em desenvolvimento, o Vite repassa `/api` para `localhost:8080`, então não é preciso configurar CORS.

### Tudo de uma vez, no servidor

```bash
cp .env.example .env          # na raiz; preencha todos os valores
docker compose --profile app up -d --build
```

O compose sobe banco, Python, backend e frontend (nginx na porta 80, repassando `/api` ao backend). Banco, Python e backend não ficam expostos à internet. A ordem é garantida por health checks: o Python só sobe com o banco pronto, e o backend só sobe depois que o `/health` do Python responde.

## Publicação no Render

A produção é descrita inteira no [`render.yaml`](render.yaml) (Blueprint), no plano gratuito:

| Recurso | Tipo no Render | Como sobe |
|---|---|---|
| `kairos-db` | PostgreSQL | banco `kairos`; o Render entrega endereço, usuário e senha aos serviços |
| `kairos-python` | Web Service (Docker, `data-python/Dockerfile`) | recebe `DB_URL`, `DB_USER` e `DB_PASSWORD` do banco; `/health` é o health check |
| `kairos-backend` | Web Service (Docker, `backend/Dockerfile`) | recebe `DB_HOST`, `DB_PORT` e `DB_NAME` do banco; `KAIROS_PYTHON_CHAVE` vem do serviço Python |
| `kairos-frontend` | Static Site | `npm ci && npm run build` em `frontend/`, publica `dist/`, com `VITE_API_URL` apontando para o backend |

Para publicar do zero:

1. No painel do Render, **New > Blueprint** e escolha este repositório. O Render lê o `render.yaml` e cria os quatro recursos.
2. Os segredos (`JWT_SECRET`, `KAIROS_PYTHON_CHAVE` e `KAIROS_USUARIO_SENHA`) são gerados pelo Render. A senha do primeiro usuário fica em **kairos-backend > Environment**.
3. Se o Render der endereços `.onrender.com` diferentes dos que estão no `render.yaml`, corrija `KAIROS_PYTHON_URL`, `KAIROS_CORS_ORIGENS` e `VITE_API_URL` e faça um novo deploy.

Cada push na `main` publica de novo (`autoDeploy`). O plano gratuito não tem rede privada, então o backend chama o Python pelo endereço público, e a chave `X-Chave-Servico` protege as rotas de dados. O banco gratuito expira 30 dias depois de criado.

## Telas

| Rota | O que faz |
|---|---|
| `/` | Apresentação do produto |
| `/login` | Entrada com e-mail e senha |
| `/painel` | Retornos combinados, níveis, segmentos, faturamento, contratos, sinais, receita com previsão e últimos envios |
| `/upload` | Envio da planilha, relatório de erros por célula, correção e histórico de envios |
| `/clientes` e `/clientes/:id` | Lista com filtros e ficha do cliente: briefing da conversa, atendimentos, análise frente aos pares, contratos, serviços e sinais |
| `/inteligencia` | Sinais, estatística da carteira e previsões, com o método escolhido e o erro de cada um |
| `/cenarios` | Simulação "e se X% dos clientes C virassem B?" e Monte Carlo com a chance de bater a meta, sem gravar nada |
| `/consultores` | Carteira de cada consultor e criação de acessos |
| `/precos` | Preço mensal de cada serviço, usado para estimar a receita de quem veio da planilha sem valor mensal |
| `/necessidades` | Referência do que cada segmento e porte de empresa precisa, base do briefing |

## Perfis de acesso

- **CONSULTOR:** faz tudo: envia planilhas, edita e exclui clientes, contratos e serviços, recalcula sinais e cria acessos.
- **CLIENTE:** só consulta. A API recusa qualquer alteração com 403.

O cadastro é aberto só para consultor: o "Criar conta" da tela de login cria uma conta CONSULTOR (nome, e-mail e senha) e já entra logado. Um consultor logado também cria acessos em `/consultores`. O primeiro usuário sai do `backend/.env`.

## Testes

```bash
cd backend && ./mvnw test                                # 17 testes da API (login, perfis, CORS, repasse ao Python, leituras)
cd frontend && node scripts/check-validacao.mjs          # validação da planilha
cd frontend && node scripts/check-cenarios.mjs           # contas da simulação de cenários
cd frontend && node scripts/check-series.mjs             # séries dos gráficos
cd data-python && .venv/bin/python teste_servico.py      # FastAPI de ponta a ponta (chave, limpeza, gravação, estatística)
cd data-python && .venv/bin/python teste_insights.py     # regras de sinais
cd data-python && .venv/bin/python teste_previsao.py     # previsões e escolha do método
cd data-python && .venv/bin/python teste_monte_carlo.py  # simulações dos cenários
```

Nenhum teste precisa do PostgreSQL: o backend usa H2 em memória e um dublê do Python, e o Python usa SQLite temporário.

## Stack

- **Frontend:** Vue 3 (Composition API), Vite, Pinia, Vue Router, Axios, Tailwind CSS v4, Chart.js, SheetJS (xlsx)
- **Backend:** Java 21, Spring Boot 3.5, Spring Web, Spring Security, Spring Data JPA/Hibernate, Bean Validation, JJWT, driver JDBC PostgreSQL, springdoc-openapi
- **Ciência de dados:** Python 3, FastAPI, Uvicorn, Pydantic, pandas, NumPy, SciPy, statsmodels, SQLAlchemy, psycopg, python-dotenv
- **Banco:** PostgreSQL. Em produção, o PostgreSQL gerenciado do Render. Em desenvolvimento, PostgreSQL 17 no Docker.
