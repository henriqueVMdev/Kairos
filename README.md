# Kairós

Projeto Integrador do SENAI (Análise e Desenvolvimento de Sistemas, 2026/02), feito com uma empresa parceira do setor de telecomunicações.

A empresa mantém a carteira comercial em planilhas Excel preenchidas à mão por pessoas diferentes. O mesmo dado aparece escrito de vários jeitos (`IND.`, `Industria`, `INDUSTRIA`), com campos em branco e capitalização misturada. O Kairós valida e padroniza essas planilhas, guarda os dados num banco e transforma a carteira em informação gerencial: concentração por segmento e nível, contratos, sinais de risco e oportunidade por cliente, previsões de receita, simulação de cenários e o roteiro do próximo atendimento de cada cliente.

## Camadas e pastas

| Pasta | Camada | O que faz | Documentação |
|---|---|---|---|
| [`frontend/`](frontend/) | Interface (Vue 3) | Telas, leitura e validação da planilha no navegador, gráficos e gestão de contas. Fala só com a API. | [frontend/README.md](frontend/README.md) |
| [`backend/`](backend/) | API (Java, Spring Boot) | Login com JWT, permissões, validação no servidor, gravação no banco e execução do Python. É a única camada que acessa o banco. | [backend/README.md](backend/README.md) |
| [`data-python/`](data-python/) | Ciência de dados (Python) | Gera os sinais (11 regras), as previsões de 6 meses e o Monte Carlo dos cenários. Lê e grava pela API. | [data-python/README.md](data-python/README.md) |
| `data-python/amostras/` | Dados de exemplo | Planilhas no formato da carteira para testar o envio. | |

## Arquitetura

```mermaid
flowchart LR
    U([Consultor no navegador])
    subgraph FE["frontend/ (Vue 3 + Vite)"]
        V[Telas, stores e validação da planilha]
    end
    subgraph BE["backend/ (Spring Boot)"]
        C[Controllers /api/**]
        S[Services: regras e validação]
        R[Repositories JPA]
        P[PipelinePython]
    end
    subgraph PY["data-python/ (pandas + statsmodels)"]
        M[main.py: previsões, sinais, Monte Carlo]
    end
    DB[(PostgreSQL na Azure<br/>H2 em desenvolvimento)]

    U --> V
    V -- "HTTP + JSON<br/>Authorization: Bearer JWT" --> C
    C --> S --> R -- "JDBC / Hibernate" --> DB
    S --> P
    P -- "processo do sistema<br/>(token em KAIROS_TOKEN)" --> M
    M -- "HTTP + JSON: lê a carteira e<br/>grava sinais e previsões" --> C
```

Três regras definem a arquitetura:

1. **Só o backend acessa o banco.** O frontend e o Python passam pela API, com o mesmo login e as mesmas permissões. Nenhuma camada guarda senha ou URL do banco além do backend.
2. **O servidor nunca confia no cliente.** O frontend valida a planilha para o consultor corrigir na hora, mas a API valida de novo tudo o que recebe (campos obrigatórios, e-mail único, perfil de acesso).
3. **O Python não é um servidor.** O backend executa `data-python/main.py` como um processo com comando fixo, e o Python chama a API de volta com o token de quem pediu a análise.

### Fluxo principal: da planilha ao sinal

```mermaid
sequenceDiagram
    actor C as Consultor
    participant F as Frontend
    participant B as Backend
    participant D as Banco
    participant P as Python

    C->>F: escolhe a planilha (.xlsx, .xls ou .csv)
    F->>F: lê, padroniza e aponta os erros por célula
    C->>F: corrige até não sobrar erro e envia
    F->>B: POST /api/clientes/lote (JWT)
    B->>B: valida de novo (obrigatórios, e-mail único, perfil)
    B->>D: grava clientes, serviços e o registro do envio
    B->>P: executa main.py
    P->>B: GET clientes, contratos, serviços, séries
    P->>P: previsões (3 métodos) e 11 regras de sinais
    P->>B: POST /api/previsoes/lote e /api/insights/lote
    B->>D: grava previsões e sinais
    F->>B: GET /api/painel
    B-->>F: carteira, sinais e previsões
```

## URLs

| Serviço | Produção | Local |
|---|---|---|
| Frontend | ainda não publicado | http://localhost:5173 |
| Backend (API) | ainda não publicado | http://localhost:8080/api |
| Python | não é um serviço web: roda dentro do servidor do backend | `data-python/main.py` |
| Banco | Azure Database for PostgreSQL (configurado por `DB_URL`) | H2 em arquivo, `backend/data/kairos` |

## Como rodar localmente

Pré-requisitos: Java 17 ou mais novo, Node 22 ou mais novo e Python 3.10 ou mais novo. A ordem importa: o backend procura o banco e o Python quando sobe, e o frontend precisa do backend para fazer login.

### 1. Banco e Python

**Banco.** Sem configuração nenhuma, o backend cria um banco H2 em arquivo (`backend/data/kairos`) e o enche com dados de exemplo. Para usar o PostgreSQL, defina `DB_URL`, `DB_USER` e `DB_PASSWORD` no `backend/.env` (passo 2). As tabelas são criadas pelo Hibernate na primeira subida.

**Python.** Crie o ambiente uma vez; o backend usa ele sozinho depois:

```bash
cd data-python
python -m venv .venv
.venv/bin/pip install -r requirements.txt     # Windows: .venv\Scripts\pip install -r requirements.txt
```

### 2. Backend (porta 8080)

Crie `backend/.env`:

```properties
# Obrigatório: chave que assina os tokens. Mínimo de 32 caracteres, nunca no GitHub.
JWT_SECRET=troque-por-um-texto-aleatorio-com-32-ou-mais-caracteres

# Primeiro usuário (CONSULTOR), criado quando a tabela de usuários está vazia.
KAIROS_USUARIO_EMAIL=consultor@kairos.local
KAIROS_USUARIO_SENHA=uma-senha-com-8-ou-mais

# Opcional: PostgreSQL. Sem DB_URL, usa o H2 em backend/data/kairos.
# DB_URL=jdbc:postgresql://SERVIDOR.postgres.database.azure.com:5432/kairos?sslmode=require
# DB_USER=...
# DB_PASSWORD=...

# Opcional: endereços do front publicado que podem chamar a API (CORS), separados por vírgula.
# KAIROS_CORS_ORIGENS=https://endereco-do-front

# Opcional: Windows (o caminho do Python do ambiente virtual muda).
# KAIROS_PIPELINE_COMANDO=.venv\Scripts\python.exe main.py
```

```bash
cd backend
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

### 3. Frontend (porta 5173)

```bash
cd frontend
npm install
npm run dev
```

Abra http://localhost:5173 e entre com o e-mail e a senha do `backend/.env`. Em desenvolvimento, o Vite repassa `/api` para `localhost:8080`. Para publicar, veja [frontend/README.md](frontend/README.md#build-e-publicação).

## Telas

| Rota | O que faz |
|---|---|
| `/` | Apresentação do produto |
| `/login` | Entrada com e-mail e senha |
| `/painel` | Retornos combinados, níveis, segmentos, faturamento, contratos, sinais, receita com previsão e últimos envios |
| `/upload` | Envio da planilha, relatório de erros por célula, correção e histórico de envios |
| `/clientes` e `/clientes/:id` | Lista com filtros e ficha do cliente: briefing da conversa, atendimentos, análise frente aos pares, contratos, serviços e sinais |
| `/inteligencia` | Todos os sinais e as previsões, com o método escolhido e o erro de cada um |
| `/cenarios` | Simulação "e se X% dos clientes C virassem B?" e Monte Carlo com a chance de bater a meta, sem gravar nada |
| `/consultores` | Carteira de cada consultor e criação de acessos |
| `/precos` | Preço mensal de cada serviço, usado para estimar a receita de quem veio da planilha |
| `/necessidades` | Referência do que cada segmento e porte de empresa precisa, base do briefing |

## Perfis de acesso

- **CONSULTOR:** faz tudo: envia planilhas, edita e exclui clientes, contratos e serviços, recalcula sinais e cria acessos.
- **CLIENTE:** só consulta. A API recusa qualquer alteração com 403.

Não existe cadastro aberto: novos acessos são criados por um consultor já logado, em `/consultores`.

## Testes

```bash
cd backend && ./mvnw test                                # API de ponta a ponta (login, CORS, permissões, envio, briefing...)
cd frontend && node scripts/check-validacao.mjs          # validação da planilha
cd frontend && node scripts/check-cenarios.mjs           # contas da simulação de cenários
cd frontend && node scripts/check-series.mjs             # séries dos gráficos
cd data-python && .venv/bin/python teste_insights.py     # regras de sinais
cd data-python && .venv/bin/python teste_previsao.py     # previsões e escolha do método
cd data-python && .venv/bin/python teste_monte_carlo.py  # simulações dos cenários
```

## Stack

- **Frontend:** Vue 3 (Composition API), Vite, Pinia, Vue Router, Tailwind CSS v4, Chart.js, SheetJS (xlsx)
- **Backend:** Java 17, Spring Boot 4.1, Spring Web MVC, Spring Security (OAuth2 Resource Server com JWT), Spring Data JPA/Hibernate, PostgreSQL e H2
- **Ciência de dados:** Python 3, pandas, NumPy, statsmodels
- **Banco:** PostgreSQL (Azure) em produção, H2 em desenvolvimento

Cada README de camada tem uma tabela com as diferenças entre essa stack e a stack de referência do enunciado, e o motivo de cada escolha.
