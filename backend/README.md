# Kairós: backend

API REST do Kairós. Faz o login, decide quem pode fazer o quê, valida tudo o que chega, grava no banco e executa o pipeline Python de análise.

Volta para a [visão geral do projeto](../README.md).

## Stack

| Tecnologia | Versão | Para quê |
|---|---|---|
| Java | 17 | Linguagem |
| Spring Boot | 4.1 | Base da aplicação, configuração e servidor embutido |
| Spring Web MVC | | Controllers REST e JSON |
| Spring Security + OAuth2 Resource Server | | Autenticação por JWT e permissões por perfil |
| Spring Security OAuth2 JOSE (Nimbus) | | Gera e confere os tokens JWT (HS256) |
| Spring Data JPA / Hibernate | | Acesso ao banco pelos repositories |
| Driver JDBC PostgreSQL | | Banco de produção (Azure) |
| H2 | | Banco de desenvolvimento, em arquivo, no modo PostgreSQL |
| springdoc-openapi | 3.1 | Documentação OpenAPI gerada a partir dos controllers |
| JUnit 5 + MockMvc | | Testes de ponta a ponta da API |

### Diferenças em relação à stack de referência

| Referência | Kairós | Por quê |
|---|---|---|
| Java 21, Spring Boot 3.5 | Java 17, Spring Boot 4.1 | O projeto usa o Spring Boot 4.1, que roda a partir do Java 17. |
| JJWT | Nimbus JOSE, que já vem com o Spring Security (`JwtEncoder` e `JwtDecoder`) | O mesmo pacote que gera o token também o confere em toda requisição, sem biblioteca a mais. |
| Bean Validation (`@Valid`) | Validação escrita nos services, com `ResponseStatusException` | As regras dependem do banco (e-mail único, código existente, cliente do consultor) e as mensagens precisam dizer qual linha da planilha está errada. |
| Backend grava só o `Usuario`; o Python grava os dados analíticos | Só o backend grava no banco; o Python grava pela API | Uma porta só para o banco: o Python passa pelo mesmo login e pelas mesmas validações que o frontend. Detalhes em [Regra de ouro](#regra-de-ouro). |
| Banco Neon | PostgreSQL na Azure (produção) e H2 (desenvolvimento) | O banco do projeto é o Azure Database for PostgreSQL. O H2 deixa qualquer pessoa rodar o projeto sem instalar banco. |

## URLs

| Ambiente | Endereço |
|---|---|
| Produção | ainda não publicado |
| Desenvolvimento | http://localhost:8080/api |
| OpenAPI (Swagger UI) | http://localhost:8080/swagger-ui.html (exige token, como o resto da API) |

## O que esta camada faz

1. **Autenticação e autorização.** `POST /api/auth/login` confere e-mail e senha (hash com BCrypt) e devolve um JWT válido por 8 horas. Em toda outra rota, o Spring Security confere a assinatura do token e o perfil dentro dele.
2. **Validação no servidor.** Cada service confere o que recebe antes de gravar: campos obrigatórios, formatos, unicidade e se o registro existe.
3. **Gravação.** Clientes, consultores, contratos, serviços, preços, atendimentos, necessidades, envios de planilha, sinais, previsões e a fotografia diária da carteira.
4. **Chamada ao Python.** Depois de cada envio de planilha e no botão "Recalcular sinais", o backend executa `data-python/main.py`. Na tela de Cenários, executa `main.py monte-carlo`.

### Regra de ouro

**Nunca confie no cliente.** Tudo o que chega pela rede pode ter sido montado à mão, sem passar pela tela.

- **O lote da planilha é validado de novo.** O frontend já confere a planilha, mas o `ClienteService.salvarLote` confere outra vez código, consultor e segmento, e recusa e-mail que já é de outro cliente (409, com o código do cliente na mensagem). Tudo numa transação: se o cliente 500 falhar, nenhum dos 499 anteriores fica gravado.
- **O perfil vem do token, não do corpo.** Quem é e o que pode fazer saem do JWT assinado; um campo `role` no JSON não muda nada.
- **Só o backend fala com o banco.** O Python lê e grava pela API com o token de quem pediu a análise, passando pelas mesmas permissões e validações.
- **O comando do Python é fixo.** Vem do `application.yaml`; nada do que o usuário digita entra nele. As premissas do Monte Carlo vão pela entrada padrão, como JSON, e o token vai por variável de ambiente (argumentos aparecem para qualquer um na lista de processos).
- **Erros não vazam detalhes.** A resposta leva a mensagem ("Cliente 9 não encontrado."), nunca o stack trace.

## Arquitetura

```mermaid
flowchart LR
    R([Requisição HTTP]) --> SEC["SecurityConfig<br/>JWT e perfil"]
    SEC -- "401 / 403" --> X([Recusada])
    SEC --> CT["controller<br/>rota, corpo, status HTTP"]
    CT --> SV["service<br/>regras e validação"]
    SV --> RP["repository<br/>Spring Data JPA"]
    RP --> DB[(PostgreSQL / H2)]
    SV --> PY["PipelinePython<br/>ProcessBuilder"]
    PY --> MAIN["data-python/main.py"]
    MAIN -- "chama a API de volta" --> R
    CT -- "DTO (record)" --> J([JSON de resposta])
```

### Pacotes

```
src/main/java/com/Kairos/Backend/
├── BackendApplication.java   # ponto de entrada
├── config/       # segurança, CORS, dados iniciais e a fotografia automática da carteira
├── controller/   # rotas REST: recebem a requisição e devolvem o status certo
├── service/      # regras de negócio, validação, transações e a execução do Python
├── repository/   # interfaces Spring Data JPA (consultas pelo nome do método)
├── model/        # entidades JPA, uma por tabela
├── dto/          # o formato do JSON de entrada e saída (records)
└── util/         # leitura das faixas de faturamento e formatação em pt-BR
```

### Padrões usados

- **Injeção por construtor.** Toda dependência chega pelo construtor e fica `final`, sem `@Autowired` em campo. A classe não existe sem o que ela precisa, e os testes conseguem montar qualquer service com dados falsos.
- **DTOs com `record`.** São 49 records no pacote `dto`. Eles definem exatamente o JSON de cada tela: a entidade nunca sai direto na resposta, então um campo novo no banco (como o hash da senha) não aparece na API por acidente. Exemplos: `ClienteDetalheDTO`, `BriefingDTO`, `LoteClientesDTO.Linha`.
- **Tratamento de erros centralizado no Spring.** Os services lançam `ResponseStatusException` com o status e a mensagem (400 dado inválido, 401 login, 403 perfil, 404 não encontrado, 409 conflito, 503 análise indisponível). O Spring transforma todas no mesmo JSON pela rota `/error`, que é liberada no `SecurityConfig` para o erro real chegar ao front. Com `server.error.include-message: always` e `include-stacktrace: never`, a resposta tem a mensagem e nunca o stack trace. Não há `@ControllerAdvice`: com um só tipo de exceção, o tratamento padrão do Spring já é o ponto único.
- **Transações.** `@Transactional` nos services que gravam mais de uma tabela (envio do lote, exclusão em cascata), para gravar tudo ou nada.
- **Fotografia automática.** `FotografiaAutomatica` é um interceptor nas rotas de clientes e contratos: depois de qualquer alteração que deu certo, grava a fotografia do dia da carteira: receita ativa, clientes e contratos (ativos, pendentes, encerrados, novos), para a carteira inteira e por segmento, nível e consultor (por cliente, só receita ativa e contratos ativos). É dela que saem as séries mensais e as previsões.

### Mapa de classes

| Domínio | Controller | Service | Entidades |
|---|---|---|---|
| Login e contas | `UsuarioController` | `UsuarioService` | `Usuario`, `Role` |
| Clientes e planilha | `ClienteController` | `ClienteService`, `ReceitaPlanilhaService` | `Cliente`, `Servico` |
| Análise do cliente | `ClienteController` | `ClienteAnaliseService` | |
| Atendimento e briefing | `AtendimentoController` | `AtendimentoService`, `BriefingService` | `Atendimento` |
| Necessidades | `NecessidadeController` | `NecessidadeService` | `Necessidade` |
| Contratos e serviços | `ContratoController`, `ServicoController` | `ContratoService`, `ServicoService` | `Contrato`, `Servico` |
| Consultores | `ConsultorController` | `ConsultorService` | `Consultor` |
| Painel | `PainelController` | `PainelService` | |
| Sinais | `InsightController` | `InsightService`, `PipelinePython` | `Insights` |
| Séries e previsões | `SerieController` | `FotografiaService`, `PrevisaoService` | `Fotografia`, `Previsao` |
| Cenários | `CenarioController` | `CenarioService`, `PipelinePython` | |
| Preços | `PrecoController` | `ReceitaPlanilhaService` | `PrecoServico` |
| Histórico de envios | `TelemetriaController` | `TelemetriaService` | `Telemetria` |
| Configuração | | | `SecurityConfig`, `UsuarioInicial`, `DadosExemplo`, `HistoricoExemplo`, `PrecosIniciais`, `NecessidadesIniciais`, `FotografiaAutomatica` |

### Modelo de dados

```mermaid
erDiagram
    CONSULTOR ||--o{ CLIENTE : atende
    CONSULTOR ||--o{ TELEMETRIA : "enviou planilha"
    CONSULTOR |o--o| USUARIO : "tem acesso"
    CLIENTE ||--o{ CONTRATO : tem
    CLIENTE ||--o{ SERVICO : contrata
    CONTRATO |o--o{ SERVICO : inclui
    CLIENTE |o--o{ INSIGHTS : "recebe sinal"
    CONTRATO |o--o{ INSIGHTS : "recebe sinal"
    CLIENTE ||--o{ ATENDIMENTO : "conversa registrada"
    FOTOGRAFIA }o..o{ PREVISAO : "mesma série (recorte, chave, métrica)"

    USUARIO {
        string email "único"
        string senhaHash
        string role "CONSULTOR ou CLIENTE"
    }
    CLIENTE {
        string codigo "único"
        string nome
        string segmento
        string nivel "A, B ou C"
        string faixaFaturamento
        string email "único"
    }
    CONTRATO {
        decimal valor
        int status "0 pendente, 1 ativo, 2 encerrado"
        date dataInicio
    }
    SERVICO {
        string nome
        string categoria
    }
    INSIGHTS {
        string tipo "anomalia, risco ou oportunidade"
        string descricao
    }
    FOTOGRAFIA {
        date data
        string recorte
        string chave
        string metrica
        double valor
    }
    PREVISAO {
        string metodo
        boolean principal
        double erro
        date mes
        double valor
        double inferior
        double superior
    }
```

Tabelas sem relação: `PRECO_SERVICO` (preço mensal por serviço) e `NECESSIDADE` (referência por segmento e porte).

## Segurança

| Rota | Quem pode |
|---|---|
| `POST /api/auth/login` e `/error` | qualquer um |
| `GET /api/**` | qualquer usuário logado (CONSULTOR ou CLIENTE) |
| `POST /api/cenarios/**` | qualquer usuário logado (simula, não grava) |
| todo o resto (`POST`, `PUT`, `PATCH`, `DELETE`) | só CONSULTOR |

- **Token:** JWT HS256 assinado com `JWT_SECRET` (32 caracteres ou mais). Claims: `sub` (e-mail), `scope` (perfil), `iat` e `exp` (8 horas). Sessão sem estado: o servidor não guarda o token; sair é o front esquecer o token.
- **Senha:** guardada só como hash (`PasswordEncoderFactories`, BCrypt).
- **CORS:** só as origens de `KAIROS_CORS_ORIGENS` (padrão `http://localhost:5173`). Outra origem recebe 403.

## Endpoints

Todos começam com `/api`. A coluna "Perfil" segue a tabela de [Segurança](#segurança).

| Método | Rota | Perfil | O que faz |
|---|---|---|---|
| POST | `/auth/login` | público | Confere e-mail e senha e devolve `{ token, email, role, consultor }` |
| POST | `/auth/cadastro` | CONSULTOR | Cria o acesso de um usuário |
| GET | `/painel` | logado | Resumo da carteira para o Painel |
| GET | `/clientes` | logado | Lista os clientes |
| GET | `/clientes/resumo` | logado | Lista com receita, contratos ativos e sinais de cada cliente |
| GET | `/clientes/{id}` | logado | Um cliente |
| GET | `/clientes/{id}/detalhe` | logado | Ficha: posição no segmento, contratos, serviços e sinais |
| GET | `/clientes/{id}/analise` | logado | Comparação com os pares: receita, mediana, serviços e evolução |
| GET | `/clientes/{id}/briefing` | logado | Perfil do negócio, necessidades que faltam e roteiro da conversa |
| POST | `/clientes` | CONSULTOR | Cria um cliente |
| POST | `/clientes/lote` | CONSULTOR | Grava a planilha validada (cria ou atualiza pelo código) |
| PUT | `/clientes/{id}` | CONSULTOR | Edita um cliente |
| POST | `/clientes/{id}/contratos` | CONSULTOR | Cria um contrato para o cliente |
| DELETE | `/clientes/{id}` | CONSULTOR | Exclui o cliente com contratos, serviços, sinais e atendimentos |
| GET | `/clientes/{id}/atendimentos` | logado | Histórico de atendimentos do cliente |
| POST | `/clientes/{id}/atendimentos` | CONSULTOR | Registra um atendimento (resumo, próximo passo, retorno) |
| PATCH | `/atendimentos/{id}/retorno` | CONSULTOR | Marca o retorno como feito ou reabre |
| DELETE | `/atendimentos/{id}` | CONSULTOR | Exclui um atendimento |
| GET | `/atendimentos/retornos` | logado | Retornos atrasados e dos próximos 7 dias |
| GET | `/contratos`, `/contratos/{id}` | logado | Contratos |
| POST | `/contratos` | CONSULTOR | Cria um contrato |
| PATCH | `/contratos/{id}/status` | CONSULTOR | Muda o status (pendente, ativo, encerrado) |
| POST | `/contratos/{id}/servicos` | CONSULTOR | Adiciona um serviço ao contrato |
| DELETE | `/contratos/{id}` | CONSULTOR | Exclui o contrato com serviços e sinais |
| GET | `/servicos`, `/servicos/{id}` | logado | Serviços |
| GET | `/servicos/por-cliente` | logado | Serviços agrupados por cliente (usado pelo Python) |
| POST | `/servicos` | CONSULTOR | Cria um serviço |
| DELETE | `/servicos/{id}` | CONSULTOR | Exclui um serviço |
| GET | `/consultores`, `/consultores/{id}` | logado | Consultores |
| GET | `/consultores/resumo` | logado | Carteira, envios e acesso de cada consultor |
| POST | `/consultores` | CONSULTOR | Cria um consultor |
| GET | `/insights`, `/insights/{id}` | logado | Sinais |
| POST | `/insights` | CONSULTOR | Cria um sinal |
| POST | `/insights/lote` | CONSULTOR | Substitui todos os sinais pelos novos (usado pelo Python) |
| POST | `/insights/recalcular` | CONSULTOR | Executa o pipeline Python |
| GET | `/fotografias/mensal` | logado | Séries mensais da carteira |
| GET | `/previsoes` | logado | Previsões de 6 meses |
| POST | `/previsoes/lote` | CONSULTOR | Grava as previsões (usado pelo Python) |
| POST | `/cenarios/monte-carlo` | logado | Simula 2.000 futuros com as premissas da tela (nada é gravado) |
| GET | `/precos` | logado | Preço mensal de cada serviço |
| PUT | `/precos` | CONSULTOR | Atualiza preços e recalcula a receita estimada |
| GET | `/necessidades` | logado | Referência de necessidades |
| POST | `/necessidades` | CONSULTOR | Cria uma necessidade |
| PUT | `/necessidades/{id}` | CONSULTOR | Edita uma necessidade |
| DELETE | `/necessidades/{id}` | CONSULTOR | Exclui uma necessidade |
| GET | `/telemetria`, `/telemetria/{id}` | logado | Histórico de envios de planilha |
| POST | `/telemetria` | CONSULTOR | Registra um envio |

## Configuração

Tudo vem do `backend/.env` (lido pelo `application.yaml`) ou de variáveis de ambiente.

| Variável | Obrigatória | Padrão | Para quê |
|---|---|---|---|
| `JWT_SECRET` | sim | | Chave dos tokens (32 caracteres ou mais) |
| `KAIROS_USUARIO_EMAIL` | não | `consultor@kairos.local` | Primeiro usuário, criado quando a tabela está vazia |
| `KAIROS_USUARIO_SENHA` | sim, na primeira subida | | Senha do primeiro usuário (8 caracteres ou mais) |
| `KAIROS_USUARIO_NOME` | não | `Ana Ribeiro` | Nome do consultor do primeiro usuário |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | não | H2 em `backend/data/kairos` | Banco PostgreSQL |
| `KAIROS_CORS_ORIGENS` | não | `http://localhost:5173` | Origens do front publicado |
| `KAIROS_DADOS_EXEMPLO` | não | `true` | Dados de exemplo quando o banco está vazio |
| `KAIROS_PIPELINE_COMANDO` | não | `.venv/bin/python main.py` | Comando do Python (no Windows: `.venv\Scripts\python.exe main.py`) |
| `KAIROS_PIPELINE_PASTA` | não | `../data-python` | Pasta do pipeline |
| `KAIROS_PIPELINE_AUTOMATICO` | não | `true` | Roda a análise depois de cada envio de planilha |

As tabelas são criadas e atualizadas pelo Hibernate (`ddl-auto: update`), sem apagar dados.

## Como rodar

```bash
cd backend
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

A API sobe em http://localhost:8080. Para a análise funcionar, crie antes o ambiente Python (veja [data-python/README.md](../data-python/README.md#como-rodar)).

### Testes

```bash
./mvnw test
```

São 21 testes de ponta a ponta com MockMvc, cada classe num banco H2 em memória (não mexe no `backend/data`):

| Classe | O que cobre |
|---|---|
| `AutenticacaoTest` | login, token, perfis, cadastro e CORS |
| `GestaoTest` | histórico de envios, resumo dos consultores, exclusões em cascata e e-mail repetido na planilha |
| `ReceitaPlanilhaTest` | receita pelo valor da planilha ou estimada pelos preços |
| `ClienteAnaliseTest` | comparação com os pares |
| `BriefingTest` | perfil, necessidades, roteiro e atendimentos |
| `SerieTest` | fotografia diária e séries mensais |
| `FaixaFaturamentoTest` | leitura das faixas de faturamento |
| `BackendApplicationTests` | o contexto do Spring sobe |
