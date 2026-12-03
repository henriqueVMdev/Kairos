# Kairós: backend

API REST do Kairós. Faz o login, decide quem pode fazer o quê, valida tudo o que chega, lê a carteira no banco para as telas e repassa ao serviço Python cada gravação e cada análise.

Volta para a [visão geral do projeto](../README.md).

## Stack

| Tecnologia | Versão | Para quê |
|---|---|---|
| Java | 21 | Linguagem |
| Spring Boot | 3.5 | Base da aplicação, configuração e Tomcat embutido |
| Spring Web | | Controllers REST, JSON e o `RestClient` que chama o Python |
| Spring Security | | Filtro do JWT, regras de acesso por perfil, CORS e BCrypt |
| Spring Data JPA / Hibernate | | Leitura das tabelas e gravação da tabela `usuarios` |
| Bean Validation (`spring-boot-starter-validation`) | | `@NotBlank`, `@Email`, `@Size`, `@Pattern`... nos DTOs, conferidos com `@Valid` |
| JJWT | 0.13 | Gera e confere os tokens JWT (HS256) |
| Driver JDBC PostgreSQL | | Conexão com o banco (o PostgreSQL do Render ou o do `compose.yaml`) |
| springdoc-openapi | 2.8 | Swagger UI (`/swagger-ui.html`) e especificação OpenAPI (`/v3/api-docs`) geradas a partir dos controllers |
| JUnit 5 + MockMvc + H2 | | Testes da API num banco em memória, sem o Python |

## URLs

| Ambiente | Endereço |
|---|---|
| Produção (Render) | https://kairos-backend-kv2w.onrender.com/api |
| Desenvolvimento | http://localhost:8080/api |
| Swagger UI | https://kairos-backend-kv2w.onrender.com/swagger-ui.html (local: http://localhost:8080/swagger-ui.html) |
| OpenAPI (JSON) | `/v3/api-docs` (aberto, como o Swagger UI) |
| Atalho pelo site | https://kairos-frontend-kv2w.onrender.com/swagger leva ao Swagger UI da API (o site não tem Swagger próprio: qualquer outro caminho que não existe volta ao início) |

Tudo, menos o login, o "Criar conta" e a documentação, exige token: abrir uma rota direto no navegador responde 401. A lista completa está em [Endpoints](#endpoints).

**Testar pelo Swagger UI:** abra `/swagger-ui.html`, rode `POST /api/auth/login` com "Try it out", copie o `token` da resposta, clique em **Authorize**, cole só o token e confirme. Daí em diante as rotas com cadeado respondem como no site (GET para qualquer perfil, o resto só para CONSULTOR). O serviço Python tem a própria documentação em `/docs`, mas ela só consegue chamar as rotas com a chave `X-Chave-Servico`.

No plano gratuito do Render o serviço dorme depois de 15 minutos sem acesso, e a primeira chamada depois disso leva até um minuto.

## O que esta camada faz

1. **Autenticação.** `POST /api/auth/login` confere e-mail e senha (hash BCrypt) e devolve um JWT válido por 8 horas. Em toda outra requisição, o `JwtFiltro` confere a assinatura, a validade e o emissor do token e diz ao Spring Security quem é o usuário.
2. **Autorização.** O `SecurityConfig` decide, num lugar só, o que cada perfil pode chamar (tabela em [Segurança](#segurança)).
3. **Validação no servidor.** Todo corpo JSON passa por Bean Validation antes de chegar ao service. Campo fora da regra devolve 400 com o nome do campo e a mensagem.
4. **Leitura para as telas.** Painel, ficha do cliente, análise frente aos pares, briefing, séries e previsões são montados aqui, a partir das tabelas, com consultas JPA somente leitura.
5. **Chamada ao Python.** Envio de planilha, edições, exclusões, recálculo dos sinais, estatística e Monte Carlo vão para o serviço FastAPI pelo `PythonCliente`.

### Regra de ouro: o backend só grava `Usuario`

O backend grava **uma** tabela: `usuarios` (login, hash da senha, perfil e consultor ligado). As tabelas analíticas (clientes, contratos, serviços, consultores, sinais, previsões, fotografias, atendimentos, preços, necessidades e envios) são do Python, que cria e grava. O backend só lê.

Isso está escrito no código, não só combinado:

- `schema.sql` cria só a tabela `usuarios`. O Hibernate sobe com `ddl-auto: validate`: não cria nem altera tabelas, só confere se as do Python batem com as entidades.
- As entidades analíticas têm `@Immutable`: o Hibernate nunca manda `UPDATE` para elas.
- Os repositórios dessas tabelas estendem `LeituraRepository`, que só tem `findAll`, `findById`, `existsById` e `count`. Não existe `save()` nem `delete()`, então uma gravação por engano nem compila.
- Só `UsuarioRepository` estende `JpaRepository`.

Toda alteração na carteira segue o mesmo caminho: controller (`@Valid`) → service (confere se o registro existe, descobre quem está logado) → `PythonCliente` → rota do FastAPI, que limpa, confere de novo e grava.

### Never trust the client

Tudo o que chega pela rede pode ter sido montado à mão, sem passar pela tela. Por isso:

- **O lote da planilha é validado de novo.** O frontend já conferiu, mas `LoteClientesDTO.Linha` repete as regras (código, consultor, segmento e nível obrigatórios; nível A, B ou C; e-mail válido; valores não negativos; até 20.000 linhas). Um lote inválido para em 400 e **nem chega ao Python** (teste `loteInvalidoPara400SemChamarOPython`).
- **Quem enviou vem do token, não do corpo.** O consultor do envio, o autor de um atendimento e o perfil saem do JWT assinado. Mandar `"role": "CONSULTOR"` ou `"consultorId": 1` no JSON não muda nada.
- **Cadastro aberto só para consultor.** `POST /api/auth/registro` é público (o "Criar conta" do login) e o perfil é fixado no servidor: o corpo não tem `role`, então ninguém escolhe o próprio perfil. Ele cria o consultor (pelo Python) e o acesso ligado a ele e já devolve o token. `POST /api/auth/cadastro`, que aceita escolher o perfil, continua exigindo um CONSULTOR logado. Como a rota é aberta, quem tem o link cria conta e passa a editar a carteira (decisão do projeto; um código de convite seria o próximo passo).
- **O login não revela quem existe.** "E-mail não cadastrado" e "senha errada" recebem a mesma mensagem.
- **O Python só aceita o backend.** A chave `KAIROS_PYTHON_CHAVE` vai no cabeçalho `X-Chave-Servico` e nunca passa pelo navegador.
- **Erros não vazam detalhes.** A resposta traz a mensagem ("Cliente 9 não encontrado."), nunca o stack trace. A causa de um erro 500 vai só para o log.

## Arquitetura

```mermaid
flowchart LR
    R([Requisição HTTP]) --> F["JwtFiltro<br/>lê o Bearer token"]
    F --> SEC["SecurityConfig<br/>rota x perfil"]
    SEC -- "401 / 403" --> E
    SEC --> CT["controller<br/>rota, @Valid, status HTTP"]
    CT -- "400 campo inválido" --> E
    CT --> SV["service<br/>regras, quem está logado"]
    SV --> RL["repository (LeituraRepository)<br/>só leitura"]
    SV --> RU["UsuarioRepository<br/>grava usuarios"]
    SV --> PC["PythonCliente<br/>RestClient + X-Chave-Servico"]
    RL --> DB[(PostgreSQL)]
    RU --> DB
    PC --> PY["data-python/api.py<br/>FastAPI"]
    PY --> DB
    SV -- "ResponseStatusException" --> E["TratamentoDeErros<br/>JSON padrão"]
    CT -- "DTO (record)" --> J([JSON de resposta])
    E --> J
```

### Pacotes

```
src/main/java/com/Kairos/Backend/
├── BackendApplication.java   # ponto de entrada
├── config/       # SecurityConfig, JwtFiltro, TratamentoDeErros, UsuarioInicial
├── controller/   # rotas REST: recebem a requisição, aplicam @Valid e devolvem o status certo
├── service/      # regras de negócio, montagem das telas, TokenService e PythonCliente
├── repository/   # interfaces Spring Data JPA (só leitura, menos a de usuários)
├── model/        # entidades JPA, uma por tabela
├── dto/          # o formato do JSON de entrada e saída (records)
└── util/         # Formatos: números e datas em pt-BR para os textos do briefing
src/main/resources/
├── application.yaml   # configuração, lida do backend/.env
└── schema.sql         # cria a tabela usuarios (a única do backend)
```

### Padrões usados

- **Injeção por construtor.** Toda dependência chega pelo construtor e fica `final`, sem `@Autowired` em campo. A classe não existe sem o que precisa, e os testes trocam qualquer dependência por um dublê (o `PythonCliente`, por exemplo).

  ```java
  public ClienteService(ClienteRepository repository, ..., PythonCliente python) {
      this.repository = repository;
      this.python = python;
  }
  ```

- **DTOs com `record`.** São 58 records no pacote `dto`. Eles definem exatamente o JSON de cada rota e carregam as regras de Bean Validation. A entidade `Usuario` nunca sai na resposta, então o hash da senha não aparece por acidente. Exemplos: `AuthDTO.Login`, `LoteClientesDTO.Linha`, `ClienteDetalheDTO`, `BriefingDTO`.

  ```java
  public record Login(
      @NotBlank(message = "informe o e-mail") String email,
      @NotBlank(message = "informe a senha") String senha) {}
  ```

- **Tratamento centralizado de erros.** `config/TratamentoDeErros` é um `@RestControllerAdvice`. Os services só lançam `ResponseStatusException` com o status e a mensagem, e nenhum controller tem `try/catch`. Toda resposta de erro sai no mesmo formato, e o frontend lê sempre o campo `mensagem`:

  ```json
  { "status": 400, "erro": "Bad Request", "mensagem": "Revise os campos: clientes[2].email: e-mail inválido",
    "campos": { "clientes[2].email": "e-mail inválido" }, "caminho": "/api/clientes/lote", "momento": "2026-11-25T21:40:00" }
  ```

  | Situação | Status |
  |---|---|
  | `@Valid` falhou, JSON quebrado, id que não é número | 400 |
  | sem token, token vencido ou inválido, login errado | 401 |
  | perfil CLIENTE tentando alterar | 403 |
  | registro não encontrado | 404 |
  | e-mail já cadastrado, conflito no banco | 409 |
  | Python recusou o dado (422 do Pydantic) | 400 |
  | Python fora do ar ou chave errada | 503 |
  | Python falhou ao processar | 502 |
  | qualquer outra exceção | 500, mensagem genérica, causa só no log |

  Os 401 e 403 do Spring Security acontecem antes do controller, então o `SecurityConfig` usa o mesmo `TratamentoDeErros.escrever` para responder no mesmo formato.

- **Transações de leitura.** `@Transactional(readOnly = true)` nos services que montam uma tela com várias consultas (detalhe, painel, briefing), para ler tudo numa conexão só.

### Mapa de classes

| Domínio | Controller | Service | Entidades (repository) |
|---|---|---|---|
| Login e contas | `UsuarioController` | `UsuarioService`, `TokenService` | `Usuario`, `Role` (`UsuarioRepository`, o único que grava) |
| Clientes e planilha | `ClienteController` | `ClienteService` | `Cliente` |
| Análise do cliente | `ClienteController` | `ClienteAnaliseService` | `Cliente`, `Contrato`, `Servico` |
| Atendimento e briefing | `AtendimentoController` | `AtendimentoService`, `BriefingService` | `Atendimento`, `Necessidade` |
| Contratos e serviços | `ContratoController`, `ServicoController` | `ContratoService`, `ServicoService` | `Contrato`, `Servico` |
| Consultores | `ConsultorController` | `ConsultorService` | `Consultor`, `Telemetria` |
| Painel | `PainelController` | `PainelService` | `Cliente`, `Contrato`, `Insights`, `Telemetria` |
| Sinais e estatística | `InsightController` | `InsightService` | `Insights` |
| Séries e previsões | `SerieController` | `FotografiaService`, `PrevisaoService` | `Fotografia`, `Previsao` |
| Cenários | `CenarioController` | `CenarioService` | |
| Preços | `PrecoController` | `PrecoService` | `PrecoServico` |
| Necessidades | `NecessidadeController` | `NecessidadeService` | `Necessidade` |
| Histórico de envios | `TelemetriaController` | `TelemetriaService` | `Telemetria` |
| Chamada ao Python | | `PythonCliente` | |
| Configuração | | `SecurityConfig`, `JwtFiltro`, `TratamentoDeErros`, `UsuarioInicial` | |

`UsuarioInicial` cria o primeiro CONSULTOR quando a tabela `usuarios` está vazia, com o e-mail e a senha do `.env`. Sem ele o primeiro acesso dependeria de alguém criar uma conta pelo "Criar conta" do login.

### Modelo de dados

```mermaid
erDiagram
    CONSULTOR ||--o{ CLIENTE : atende
    CONSULTOR ||--o{ TELEMETRIA : "enviou planilha"
    CONSULTOR |o--o{ USUARIOS : "tem acesso"
    CLIENTE ||--o{ CONTRATO : tem
    CLIENTE ||--o{ SERVICO : contrata
    CONTRATO |o--o{ SERVICO : inclui
    CLIENTE |o--o{ INSIGHTS : "recebe sinal"
    CONTRATO |o--o{ INSIGHTS : "recebe sinal"
    CLIENTE ||--o{ ATENDIMENTOS : "conversa registrada"

    USUARIOS {
        string email "único"
        string senha_hash "BCrypt"
        string role "CONSULTOR ou CLIENTE"
    }
    CLIENTE {
        string codigo "único"
        string nome
        string segmento
        char nivel "A, B ou C"
        string faixa_faturamento
        double faixa_ordem
        string email "único"
    }
    CONTRATO {
        double valor
        int status "0 pendente, 1 ativo, 2 encerrado"
        date data_inicio
        string origem "planilha, estimado ou vazio"
    }
    INSIGHTS {
        string tipo "anomalia, risco ou oportunidade"
        string descricao
    }
```

Só `USUARIOS` é do backend. As outras são criadas e gravadas pelo Python (`data-python/banco.py`). Sem relação: `fotografias`, `previsoes`, `precos_servicos` e `necessidades`.

## Segurança

| Rota | Quem pode |
|---|---|
| `POST /api/auth/login` e `/error` | qualquer um |
| `GET /api/**` | qualquer usuário logado (CONSULTOR ou CLIENTE) |
| `POST /api/cenarios/**` | qualquer usuário logado (simula, não grava) |
| todo o resto (`POST`, `PUT`, `PATCH`, `DELETE`) | só CONSULTOR |

- **Token:** JWT HS256 assinado com `JWT_SECRET` (32 caracteres ou mais; com menos o backend nem sobe). Claims: `sub` (e-mail), `scope` (perfil), `iss` (`kairos`), `iat` e `exp` (8 horas). Sessão sem estado: o servidor não guarda o token, e sair é o front esquecer o token.
- **Senha:** guardada só como hash BCrypt (`PasswordEncoderFactories`), de 8 a 72 caracteres.
- **CORS:** só as origens de `KAIROS_CORS_ORIGENS` (padrão `http://localhost:5173`), com os cabeçalhos `Authorization` e `Content-Type`.
- **CSRF desligado:** o token vai no cabeçalho `Authorization`, não em cookie, então não há sessão para um site de fora sequestrar.

## Endpoints

Todos começam com `/api`. "Python" indica que o backend repassa a chamada ao serviço de dados, que grava ou calcula.

| Método | Rota | Perfil | O que faz | Python |
|---|---|---|---|---|
| POST | `/auth/login` | público | Confere e-mail e senha e devolve `{ token, email, role, consultor }` | |
| GET | `/saude` | aberta | Responde `ok`; a tela de login chama ao abrir para acordar o backend (e o Python) no plano gratuito do Render | |
| POST | `/auth/registro` | aberta | "Criar conta": cria um consultor e o acesso dele (`nome`, `email`, `senha`); perfil sempre CONSULTOR; devolve o token | |
| POST | `/auth/cadastro` | CONSULTOR | Cria o acesso de um usuário (`email`, `senha`, `role`, `consultorId`) | |
| GET | `/painel` | logado | Resumo da carteira para o Painel | |
| GET | `/clientes` | logado | Lista os clientes | |
| GET | `/clientes/resumo` | logado | Lista com receita, contratos ativos e sinais de cada cliente | |
| GET | `/clientes/{id}` | logado | Um cliente | |
| GET | `/clientes/{id}/detalhe` | logado | Ficha: posição no segmento, contratos, serviços e sinais | |
| GET | `/clientes/{id}/analise` | logado | Comparação com os pares: receita, mediana, serviços e evolução | |
| GET | `/clientes/{id}/briefing` | logado | Perfil do negócio, necessidades que faltam e roteiro da conversa | |
| POST | `/clientes/lote` | CONSULTOR | Grava a planilha (cria ou atualiza pelo código); responde `{ criados, atualizados, descartados }` | sim |
| PUT | `/clientes/{id}` | CONSULTOR | Edita um cliente | sim |
| DELETE | `/clientes/{id}` | CONSULTOR | Exclui o cliente com contratos, serviços, sinais e atendimentos | sim |
| POST | `/clientes/{id}/contratos` | CONSULTOR | Cria um contrato para o cliente | sim |
| GET | `/clientes/{id}/atendimentos` | logado | Histórico de atendimentos do cliente | |
| POST | `/clientes/{id}/atendimentos` | CONSULTOR | Registra um atendimento (o autor vem do login) | sim |
| PATCH | `/atendimentos/{id}/retorno` | CONSULTOR | Marca o retorno como feito ou reabre | sim |
| DELETE | `/atendimentos/{id}` | CONSULTOR | Exclui um atendimento | sim |
| GET | `/atendimentos/retornos` | logado | Retornos atrasados e dos próximos 7 dias | |
| GET | `/contratos`, `/contratos/{id}` | logado | Contratos | |
| PATCH | `/contratos/{id}/status` | CONSULTOR | Muda o status (0 pendente, 1 ativo, 2 encerrado) | sim |
| POST | `/contratos/{id}/servicos` | CONSULTOR | Adiciona um serviço ao contrato | sim |
| DELETE | `/contratos/{id}` | CONSULTOR | Exclui o contrato com serviços e sinais | sim |
| GET | `/servicos`, `/servicos/{id}` | logado | Serviços | |
| GET | `/servicos/por-cliente` | logado | Serviços agrupados por cliente | |
| DELETE | `/servicos/{id}` | CONSULTOR | Exclui um serviço | sim |
| GET | `/consultores`, `/consultores/{id}` | logado | Consultores | |
| GET | `/consultores/resumo` | logado | Carteira, envios e acesso de cada consultor | |
| POST | `/consultores` | CONSULTOR | Cria um consultor | sim |
| GET | `/insights`, `/insights/{id}` | logado | Sinais | |
| POST | `/insights/recalcular` | CONSULTOR | Refaz fotografia, previsões e sinais e devolve o resumo | sim |
| GET | `/analise/estatisticas` | logado | Média, mediana, desvio padrão, amplitude, CV e quartis | sim |
| GET | `/fotografias/mensal` | logado | Séries mensais da carteira | |
| GET | `/previsoes` | logado | Previsões de 6 meses | |
| POST | `/cenarios/monte-carlo` | logado | Simula 2.000 futuros com as premissas da tela (nada é gravado) | sim |
| GET | `/precos` | logado | Preço mensal de cada serviço | |
| PUT | `/precos` | CONSULTOR | Atualiza preços e recalcula a receita estimada | sim |
| GET | `/necessidades` | logado | Referência de necessidades | |
| POST | `/necessidades` | CONSULTOR | Cria uma necessidade | sim |
| PUT | `/necessidades/{id}` | CONSULTOR | Edita uma necessidade | sim |
| DELETE | `/necessidades/{id}` | CONSULTOR | Exclui uma necessidade | sim |
| GET | `/telemetria`, `/telemetria/{id}` | logado | Histórico de envios de planilha | |

Exemplo de login:

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"consultor@kairos.local","senha":"uma-senha-forte"}'
# {"token":"eyJhbGciOiJIUzI1NiJ9...","email":"consultor@kairos.local","role":"CONSULTOR","consultor":"Ana Ribeiro"}

curl http://localhost:8080/api/painel -H "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9..."
```

## Configuração

Tudo vem do `backend/.env` (importado pelo `application.yaml`) ou de variáveis de ambiente do servidor.

| Variável | Obrigatória | Padrão | Para quê |
|---|---|---|---|
| `JWT_SECRET` | sim | | Chave dos tokens (32 caracteres ou mais) |
| `KAIROS_PYTHON_CHAVE` | sim | | Chave enviada ao Python em `X-Chave-Servico` (a mesma nos dois lados) |
| `KAIROS_PYTHON_URL` | não | `http://localhost:8000` | Endereço do serviço Python |
| `KAIROS_USUARIO_EMAIL` | não | `consultor@kairos.local` | Primeiro usuário, criado quando a tabela está vazia |
| `KAIROS_USUARIO_SENHA` | sim, na primeira subida | | Senha do primeiro usuário (8 caracteres ou mais) |
| `KAIROS_USUARIO_NOME` | não | `Ana Ribeiro` | Consultor ligado ao primeiro usuário |
| `DB_URL` | não | `jdbc:postgresql://localhost:5432/kairos` | Banco, no formato JDBC (`jdbc:postgresql://SERVIDOR:5432/kairos?sslmode=require`) |
| `DB_HOST`, `DB_PORT`, `DB_NAME` | não | `localhost` / `5432` / `kairos` | Montam a URL quando não há `DB_URL`. É assim que o `render.yaml` passa o banco |
| `DB_USER`, `DB_PASSWORD` | não | `kairos` / `kairos` | Usuário e senha do banco |
| `KAIROS_CORS_ORIGENS` | não | `http://localhost:5173` | Endereços do front publicado, separados por vírgula. No Render: `https://kairos-frontend-kv2w.onrender.com` |

## Como rodar

O banco e o Python precisam estar de pé antes: o Python cria as tabelas e o backend só confere (veja a [ordem no README geral](../README.md#como-rodar-localmente)).

```bash
cd backend
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

A API sobe em http://localhost:8080. Se uma tabela do Python estiver faltando ou diferente, o Hibernate para a subida e diz qual tabela ou coluna não bate. Se o Python cair depois, as leituras continuam funcionando e as alterações respondem 503.

Para gerar o `.jar`: `./mvnw package`, que cria `target/Backend-0.0.1-SNAPSHOT.jar`. O `Dockerfile` faz o mesmo em duas etapas (JDK para compilar, só o JRE na imagem final, rodando sem root).

### Testes

```bash
./mvnw test
```

São 17 testes com MockMvc num H2 em memória. O Python não sobe: os testes trocam o `PythonCliente` por um dublê e conferem o que seria enviado.

| Classe | O que cobre |
|---|---|
| `AutenticacaoTest` | login certo e errado, token falso ou de outra chave (401), perfil CLIENTE só consulta (403), cadastro com e-mail repetido (409), CORS |
| `RepasseAoPythonTest` | lote válido vai ao Python com o consultor do login; lote inválido para em 400 sem chamar o Python; erro do Python chega ao front com o mesmo código; contrato e preço inválidos param na validação; autor do atendimento vem do login |
| `LeituraTest` | briefing, análise frente aos pares, séries mensais e resumo dos consultores lidos das tabelas |
