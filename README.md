# Kairós

Projeto Integrador do SENAI (Análise e Desenvolvimento de Sistemas, 2026/02), feito com uma empresa parceira do setor de telecomunicações.

A empresa mantém a carteira comercial em planilhas Excel preenchidas à mão por pessoas diferentes. O Kairós valida e padroniza essas planilhas, guarda os dados num banco e transforma a carteira em informação gerencial: concentração por segmento e nível, contratos, sinais de risco e oportunidade por cliente e simulação de cenários.

## Telas

| Rota | O que faz |
|---|---|
| `/` | Apresentação do produto |
| `/login` | Entrada com e-mail e senha (JWT) |
| `/painel` | Visão geral da carteira: retornos combinados nos atendimentos, níveis, segmentos, faturamento, contratos, sinais e últimos envios |
| `/upload` | Envio da planilha (.xlsx, .xls, .csv), relatório de erros por célula, correção e histórico de envios |
| `/clientes` e `/clientes/:id` | Lista com filtros e ficha do cliente: briefing da conversa (perfil, roteiro e necessidades que faltam), registro de atendimentos com retorno, edição, contratos, serviços, sinais e exclusão |
| `/necessidades` | Referência do que cada segmento e porte de empresa precisa; é a base do briefing da ficha |
| `/inteligencia` | Todos os sinais gerados pela análise (anomalia, risco, oportunidade) e as previsões |
| `/cenarios` | Simulação: "e se X% dos clientes C virassem B?", trajetória de 6 meses e Monte Carlo com chance de bater a meta, sem gravar nada |
| `/consultores` | Carteira de cada consultor e criação de acesso ao sistema |

## Stack

- **Frontend:** Vue 3, Pinia, Vue Router, Tailwind CSS v4 (Vite)
- **Backend:** Java 17, Spring Boot, Spring Data JPA, Spring Security com JWT
- **Banco:** PostgreSQL (Azure) em produção; H2 em arquivo para desenvolvimento
- **Análise de dados:** Python (pipeline de insights em `data-python/`)

## Como rodar

Precisa de Java 17+, Node 22+ e Python 3.

### 1. Backend (porta 8080)

Crie `backend/.env`:

```properties
# Obrigatório: chave que assina os tokens. Mínimo de 32 caracteres, nunca no GitHub.
JWT_SECRET=troque-por-um-texto-aleatorio-com-32-ou-mais-caracteres

# Primeiro usuário (CONSULTOR), criado quando a tabela de usuários está vazia.
KAIROS_USUARIO_EMAIL=consultor@kairos.local
KAIROS_USUARIO_SENHA=uma-senha-com-8-ou-mais

# Opcional: sem DB_URL, usa o H2 em backend/data/kairos.
# DB_URL=jdbc:postgresql://SERVIDOR.postgres.database.azure.com:5432/kairos?sslmode=require
# DB_USER=...
# DB_PASSWORD=...

# Opcional: endereços do front publicado que podem chamar a API (CORS), separados por vírgula.
# Só precisa quando front e API ficam em endereços diferentes. Padrão: http://localhost:5173
# KAIROS_CORS_ORIGENS=https://endereco-do-front

# Opcional: dados de exemplo quando o banco está vazio (padrão: true).
# KAIROS_DADOS_EXEMPLO=false
```

```bash
cd backend
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

### 2. Pipeline de análise (Python)

O backend roda `data-python/main.py` sozinho depois de cada envio de planilha e no botão "Recalcular sinais". Ele gera os sinais (11 regras) e as previsões de 6 meses (regressão linear, Holt e Holt-Winters, escolhidas pelo menor erro num teste com os últimos meses). Basta criar o ambiente uma vez:

```bash
cd data-python
python -m venv .venv
.venv/bin/pip install -r requirements.txt     # Windows: .venv\Scripts\pip install -r requirements.txt
```

No Windows, configure também `KAIROS_PIPELINE_COMANDO=.venv\Scripts\python.exe main.py` no `backend/.env`.

Para rodar o pipeline à mão, copie `data-python/.env.example` para `data-python/.env`, preencha `API_EMAIL` e `API_SENHA` (um usuário CONSULTOR) e rode `.venv/bin/python main.py` com o backend ligado.

### 3. Frontend (porta 5173)

```bash
cd frontend
npm install
npm run dev
```

Abra http://localhost:5173 e entre com o usuário do `backend/.env`. Em desenvolvimento, o Vite repassa `/api` para o backend (`vite.config.js`). No build de produção, defina `VITE_API_URL` com o endereço da API publicada terminando em `/api` (ex.: `https://api.exemplo.com/api`) e coloque o endereço do front em `KAIROS_CORS_ORIGENS` no `backend/.env`.

## Perfis de acesso

- **CONSULTOR:** faz tudo: envia planilhas, edita e exclui clientes, contratos e serviços, recalcula sinais e cria acessos em `/consultores`.
- **CLIENTE:** só consulta. A API recusa qualquer alteração com 403.

Não existe cadastro aberto: novos acessos são criados por um consultor já logado.

## Testes

```bash
cd backend && ./mvnw test                         # login, CORS, permissões, envio, consultores, exclusão, histórico, briefing
cd frontend && node scripts/check-validacao.mjs   # validação da planilha de exemplo
cd frontend && node scripts/check-cenarios.mjs    # contas da simulação de cenários
cd data-python && .venv/bin/python teste_insights.py   # regras de insights
cd data-python && .venv/bin/python teste_previsao.py   # previsões e escolha do método
cd data-python && .venv/bin/python teste_monte_carlo.py   # simulações dos cenários
```

## Estrutura

```
backend/        API Spring Boot (controller -> service -> repository -> banco)
frontend/       Aplicação Vue (Views = telas, Stores = estado Pinia, lib = API e cálculos)
data-python/    Pipeline de insights: lê a API, aplica as regras, grava os sinais
  amostras/     Planilhas de exemplo no formato da carteira
```
