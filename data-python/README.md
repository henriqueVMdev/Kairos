# Kairós: ciência de dados (Python)

Serviço de dados do Kairós, em FastAPI. É a camada que o enunciado chama de `analytics-python/`; no repositório, a pasta é `data-python/`.

Ele recebe do backend as linhas da planilha, limpa e grava a carteira no PostgreSQL e, em seguida, calcula a fotografia do dia, as previsões de 6 meses e os 11 sinais (anomalia, risco e oportunidade). Também calcula a estatística descritiva da carteira e roda o Monte Carlo da tela de Cenários.

Volta para a [visão geral do projeto](../README.md).

## Stack

| Tecnologia | Para quê |
|---|---|
| Python 3.10 ou mais novo (a imagem Docker usa 3.12) | Linguagem (o código usa a sintaxe `str \| None`) |
| FastAPI | Rotas HTTP, injeção da checagem da chave (`Depends`) e documentação automática em `/docs` e `/redoc` |
| Uvicorn | Servidor ASGI que roda o FastAPI (`python api.py`) |
| Pydantic | Modelos do JSON de entrada e saída. Tipo errado ou campo faltando vira 422 antes de chegar ao código |
| pandas | Tabelas de clientes e contratos, agrupamentos, quartis, médias, séries mensais |
| NumPy | Regressão linear, desvio padrão, percentis e sorteios do Monte Carlo |
| SciPy | Base numérica do statsmodels (otimização dos parâmetros do Holt e do Holt-Winters) |
| statsmodels | Suavização exponencial de Holt e Holt-Winters |
| SQLAlchemy | Tabelas (ORM), transações e consultas |
| psycopg | Driver do PostgreSQL usado pelo SQLAlchemy |
| python-dotenv | Lê `data-python/.env` e `backend/.env` |
| httpx | Usado pelo `TestClient` do FastAPI nos testes |

## URLs

| Caminho | Produção (Render) | Local | Chave | O que é |
|---|---|---|---|---|
| `/health` | https://kairos-python-kv2w.onrender.com/health | http://localhost:8000/health | não | Health check: `{"status": "ok", "banco": "ok"}`, ou 503 se o banco não responde |
| `/docs` | https://kairos-python-kv2w.onrender.com/docs | http://localhost:8000/docs | não | Documentação interativa (Swagger UI), gerada das rotas e dos modelos Pydantic |
| `/redoc` | https://kairos-python-kv2w.onrender.com/redoc | http://localhost:8000/redoc | não | A mesma documentação, em formato de leitura |
| todas as outras rotas | | | sim | Exigem o cabeçalho `X-Chave-Servico` com `KAIROS_PYTHON_CHAVE`; sem ela, 401 |

Localmente o serviço escuta em `127.0.0.1:8000`: só a própria máquina alcança, porque só o backend chama. No `docker compose` ele fica na rede interna, sem porta publicada. No Render o plano gratuito não tem rede privada, então o serviço fica na internet (a imagem Docker usa `HOST=0.0.0.0`) e a chave protege as rotas de dados. Pelo `/docs` de produção dá para ver as rotas, mas chamá-las exige a chave.

### Rotas

| Método | Rota | O que faz |
|---|---|---|
| GET | `/health` | O serviço e o banco estão de pé? |
| POST | `/clientes/lote` | Limpa a planilha, grava (upsert pelo código) e agenda o recálculo em segundo plano |
| PUT, DELETE | `/clientes/{id}` | Edita ou exclui um cliente (com contratos, serviços, sinais e atendimentos) |
| POST | `/clientes/{id}/contratos` | Cria um contrato |
| PATCH | `/contratos/{id}/status` | Muda o status do contrato |
| POST | `/contratos/{id}/servicos` | Adiciona um serviço ao contrato |
| DELETE | `/contratos/{id}`, `/servicos/{id}` | Exclui contrato ou serviço |
| POST | `/clientes/{id}/atendimentos` | Registra um atendimento |
| PATCH, DELETE | `/atendimentos/{id}/retorno`, `/atendimentos/{id}` | Marca o retorno ou exclui o atendimento |
| POST, PUT, DELETE | `/necessidades`, `/necessidades/{id}` | Referência de necessidades por segmento e porte |
| PUT | `/precos` | Grava os preços e recalcula a receita estimada da carteira |
| POST | `/consultores` | Cria um consultor |
| POST | `/analise/recalcular` | Fotografia, previsões e sinais; espera terminar e devolve o resumo |
| GET | `/analise/estatisticas` | Média, mediana, desvio padrão, amplitude, CV e quartis |
| POST | `/cenarios/monte-carlo` | 2.000 simulações dos próximos 6 meses (não grava nada) |

As regras de negócio que falham viram `{"detail": "mensagem"}` com 400, 404 ou 409. O backend repassa essa mensagem ao frontend.

## Arquivos

| Arquivo | O que faz |
|---|---|
| `api.py` | Porta de entrada: app FastAPI, modelos Pydantic, checagem da chave, rotas e tratamento de erros |
| `main.py` | Orquestra o pipeline: `processar_lote` (limpar e gravar) e `recalcular` (fotografia, previsões, sinais) |
| `limpeza.py` | Normalização e descarte das linhas da planilha |
| `carteira.py` | Gravação da carteira: upsert de clientes, serviços, contrato automático da receita, validações de negócio |
| `banco.py` | SQLAlchemy: conexão, tabelas, transação (`sessao`) e leitura para `DataFrame` (`ler`) |
| `analise.py` | Estatística descritiva da carteira e de cada segmento |
| `fotografia.py` | Fotografia diária da carteira e séries mensais |
| `previsao.py` | Previsões de 6 meses com três métodos e escolha pelo menor erro |
| `insights.py` | As 11 regras de sinais |
| `monte_carlo.py` | Simulações da tela de Cenários |
| `exemplos.py` | Dados de demonstração quando o banco está vazio (desligável) |
| `config.py` | Lê as variáveis de ambiente e os `.env` |
| `teste_*.py` | Testes com `assert`, sem framework |
| `amostras/` | Planilhas de exemplo (limpa e com erros) e o relatório de validação |

## Pipeline

```mermaid
flowchart TD
    B(["backend: PythonCliente<br/>POST /clientes/lote + X-Chave-Servico"]) --> API

    subgraph API["api.py (FastAPI)"]
        K["verificar_chave<br/>401 sem a chave"] --> PD["Pydantic: Lote / LinhaPlanilha<br/>422 se o formato não bate"]
    end

    PD --> M1["main.processar_lote"]
    M1 --> L["limpeza.limpar_lote<br/>normaliza, junta por código, descarta"]
    L --> C["carteira.salvar_lote<br/>upsert pelo código, serviços,<br/>contrato da receita, envio"]
    C --> BD1["banco.sessao<br/>uma transação: tudo ou nada"]
    BD1 --> R1(["resposta: criados, atualizados, descartados"])

    BD1 -. "BackgroundTasks<br/>depois da resposta" .-> M2["main.recalcular<br/>(uma análise por vez)"]
    M2 --> F["fotografia.registrar_hoje<br/>números do dia"]
    F --> S["fotografia.series_mensais"]
    S --> P["previsao.gerar<br/>3 métodos, teste com o passado"]
    P --> I["insights.gerar<br/>11 regras (2 usam as previsões)"]
    I --> BD2["banco: substitui previsoes e insights"]

    E(["GET /analise/estatisticas"]) --> AN["analise.estatisticas"] --> BD3["banco.ler → DataFrame"]
```

### Processamento em lote

- **Um lote, uma transação.** `banco.sessao()` abre uma transação para o envio inteiro. Se um cliente falha (por exemplo, e-mail que já é de outro cliente, 409), nenhum cliente daquele envio fica gravado.
- **Upsert pelo código.** Código novo cria o cliente; código conhecido atualiza. Os serviços que vieram da planilha são substituídos pela lista nova, e os que foram cadastrados num contrato pela tela ficam.
- **Receita da planilha.** A planilha não traz contrato. Se ela trouxe "Valor mensal", o cliente ganha um contrato automático com esse valor (`origem = "planilha"`). Se não trouxe e o cliente não tem contrato cadastrado à mão, o contrato é a soma dos preços dos serviços (`origem = "estimado"`).
- **Envio registrado.** Cada lote grava uma linha em `telemetria` (arquivo, linhas, consultor de quem enviou), que alimenta o histórico de envios.
- **Recálculo em segundo plano.** A resposta volta logo. O recálculo roda depois, com uma trava (`threading.Lock`) para dois envios seguidos não rodarem duas análises ao mesmo tempo.
- **Leitura em lote.** A análise lê cada tabela numa consulta só (`banco.ler`) e trabalha com `DataFrame`.
- **Gravação em lote.** Previsões e sinais são substituídos de uma vez: a análise é refeita inteira, então um sinal que deixou de valer some.

### Quem grava o quê

O Python cria todas as tabelas analíticas (`banco.criar_tabelas`, na subida) e é o único que grava nelas. A tabela `usuarios` é do backend: aqui ela só é lida (para saber o login de cada consultor na regra "Carteira parada"). Os nomes de tabelas e colunas são os que o Hibernate espera, e o backend confere isso ao subir (`ddl-auto: validate`).

## Limpeza e normalização

O frontend já valida a planilha e o backend confere o formato de novo, mas o Python limpa tudo outra vez: é ele quem grava, e quem chamar a rota direto (pelo `/docs`, por exemplo) passa pelas mesmas regras. Tudo está em `limpeza.py`, uma função por tipo de dado.

### Textos

| Regra | Antes | Depois |
|---|---|---|
| Espaços no começo, no fim e repetidos | `"  Ana   Ribeiro "` | `"Ana Ribeiro"` |
| Texto vazio | `"   "` | vazio (`None`) |
| Nome todo em maiúsculas ou minúsculas vira nome próprio | `"MARIA DA SILVA"` | `"Maria da Silva"` |
| Preposições (`da`, `de`, `do`, `das`, `dos`, `e`) ficam minúsculas no meio | `"carla dos santos e souza"` | `"Carla dos Santos e Souza"` |
| Capitalização já misturada é respeitada | `"Ana DE Souza"` | `"Ana DE Souza"` |
| Nível em maiúscula | `" b "` | `"B"` |
| E-mail em minúsculas | `" Ana@Empresa.COM "` | `"ana@empresa.com"` |
| Telefone com DDD fica como veio | `"(11) 98765-4321"` | `"(11) 98765-4321"` |

### Sinônimos de segmento

O segmento é comparado sem acento e em maiúsculas com uma tabela de sinônimos. Segmento fora da lista é aceito, e só a capitalização é padronizada.

| Antes | Depois |
|---|---|
| `IND.`, `IND`, `industria`, `INDÚSTRIA` | `Indústria` |
| `COM.`, `COM`, `comercio` | `Comércio` |
| `SERV.`, `SERV`, `servico`, `SERVIÇOS` | `Serviços` |
| `TECNOLOGIA` (fora da lista) | `Tecnologia` |
| `Agronegócio` (fora da lista, já bem escrito) | `Agronegócio` |

### Serviços

Separados por `;` `,` `|` `/` ou quebra de linha. A repetição (sem diferenciar maiúsculas, acentos e espaços) fica uma vez só, na primeira forma em que apareceu.

| Antes | Depois |
|---|---|
| `"Link dedicado;telefonia IP; Link  dedicado"` | `["Link dedicado", "telefonia IP"]` |
| `"Internet \| TV / Telefonia IP"` | `["Internet", "TV", "Telefonia IP"]` |
| 2 linhas do código 2001, uma com `Link dedicado` e outra com `Telefonia IP` | 1 cliente com `["Link dedicado", "Telefonia IP"]` |

### Datas

| Antes | Depois | Formato |
|---|---|---|
| `"17/09/2026"` | `date(2026, 9, 17)` | dia/mês/ano, o jeito brasileiro |
| `"17/09/26"` | `date(2026, 9, 17)` | ano com dois dígitos |
| `"17-09-2026"` | `date(2026, 9, 17)` | com traço |
| `"2026-09-17"` | `date(2026, 9, 17)` | ISO, como a API manda |
| `46282` | `date(2026, 9, 17)` | número de série do Excel (dias desde 30/12/1899) |
| `"ontem"` | vazio | ilegível: o campo é descartado |

As datas aparecem nos contratos e atendimentos (`dataInicio`, `retornoEm`). Nas séries, tudo vira mês (`pd.Period("2026-11", "M")`), para comparar meses e não dias.

### Valores

| Antes | Depois | Regra |
|---|---|---|
| `"R$ 1.800,50"` | `1800.5` | tira `R$` e espaços; vírgula é o decimal |
| `"1800,50"` | `1800.5` | |
| `"1.800"` | `1800.0` | ponto seguido de 3 dígitos separa milhar |
| `1800` | `1800.0` | já numérico |
| `"mil reais"` | vazio | tem letras: ilegível |
| `"-200"` no valor mensal | vazio | negativo é descartado |
| 2 linhas do mesmo cliente com `"1.200"` e `"600,50"` | `1800.5` | valores do mesmo cliente se somam |

### Faixa de faturamento

O texto da faixa é guardado como veio, para a tela mostrar. Ao lado, `faixa_referencia` calcula um número em reais (`faixa_ordem`) para ordenar e comparar clientes.

| Antes | Referência | Regra |
|---|---|---|
| `"Até 360 mil"` | `180000` | metade do limite |
| `"360 mil a 4,8 milhões"` | `2580000` | meio do intervalo |
| `"1 a 5 milhões"` | `3000000` | o primeiro número herda a unidade do segundo |
| `"Acima de 30 milhões"` | `45000000` | 1,5 vez o limite (estimativa sem teto) |
| `"R$ 150.000"` | `150000` | valor exato: vai para `faturamento` |
| `"não informado"` | vazio | sem número |

### Regras de descarte

Uma linha inteira só é descartada quando não dá para saber de quem ela é. Um campo ruim descarta só o campo. Cada descarte volta na resposta com a posição da linha, o código e o motivo, e a tela mostra quantos houve.

| Situação | O que acontece | Motivo devolvido |
|---|---|---|
| Sem código, consultor ou segmento | linha descartada | `sem código, consultor ou segmento` |
| Nível diferente de A, B ou C | linha descartada | `nível "D" inválido (use A, B ou C)` |
| Código repetido com outro consultor, segmento, nível ou faixa | a linha repetida é descartada | `código repetido com outro consultor, segmento, nível ou faixa` |
| Código repetido com os mesmos dados | **não** é descarte: junta serviços e soma o valor | |
| E-mail fora do formato | só o e-mail sai | `e-mail fora do formato descartado` |
| Telefone sem DDD + 8 ou 9 dígitos | só o telefone sai | `telefone sem DDD + 8 ou 9 dígitos descartado` |
| Valor mensal negativo ou ilegível | só o valor sai | `valor mensal negativo ou ilegível descartado` |
| Faturamento negativo | só o faturamento sai | `faturamento negativo descartado` |
| Serviço repetido no mesmo cliente | a repetição sai | |
| Nenhuma linha válida no envio | o envio inteiro é recusado (400) | `Nenhuma linha válida no envio: ...` |

Na análise, cada cálculo deixa de fora o que não serve para ele, sem apagar nada do banco:

| Situação | O que acontece | Por quê |
|---|---|---|
| Cliente sem faturamento e sem faixa | fica fora das regras de faturamento | não há valor para comparar |
| Segmento com menos de 4 clientes | sem regra de anomalia nesse segmento | com 2 ou 3 clientes, qualquer diferença pareceria anomalia |
| Grupo de pares com menos de 3 clientes | sem venda cruzada | "a maioria dos pares" não diz nada com 1 ou 2 |
| Série com menos de 6 meses | sem previsão | histórico curto demais |
| Mês atual em métricas de fluxo (novos contratos) | fora da série | o mês ainda não acabou e pareceria uma queda |
| Mês sem fotografia (sistema desligado) | repete o valor do mês anterior | a série precisa de um valor por mês, sem buracos |
| Mês com valor real 0 no teste do erro | fora do cálculo do erro | não dá para dividir por zero |
| Previsão que errou mais de 20% no teste | vai para o gráfico, mas não vira sinal | alerta com previsão ruim seria ruído |

## Análise e estatística

### Estatística descritiva (`analise.py`)

`GET /analise/estatisticas` calcula, para a carteira inteira e para cada segmento, duas medidas: a **receita mensal** de cada cliente (soma dos contratos ativos; quem não paga entra com 0) e o **faturamento** anual (o exato ou a referência da faixa). A tela de Inteligência mostra o resultado.

Exemplo com a receita mensal de quatro clientes, `[1.000, 2.000, 3.000, 10.000]`:

| Medida | Resultado | Como é calculada | O que diz |
|---|---|---|---|
| Média | 4.000 | soma / quantidade | puxada para cima pelo cliente de 10.000 |
| Mediana | 2.500 | valor do meio com a lista em ordem | não se deixa puxar pelo cliente gigante |
| Desvio padrão | 4.082 | desvio amostral (n − 1), `Series.std()` | o quanto os valores se espalham em volta da média |
| Amplitude | 9.000 | máximo − mínimo | distância entre o menor e o maior cliente |
| Coeficiente de variação | 102% | desvio / média × 100 | acima de uns 30%, a carteira é desigual e a média sozinha engana |
| Quartis Q1, Q2, Q3 | 1.750, 2.500, 4.750 | `Series.quantile([0.25, 0.5, 0.75])`, interpolação linear | abaixo deles ficam 25%, 50% e 75% dos clientes |
| IQR | 3.000 | Q3 − Q1 | a largura do "meio" da carteira, base da regra de anomalia |

Com um valor só, o desvio é 0. Com média zero, o CV fica vazio (não dá para dividir).

### Onde cada medida é usada

| Medida | Onde | Para quê |
|---|---|---|
| Quartis e IQR | `insights.py`, anomalia de faturamento | fora do padrão = acima de Q3 + 1,5 × IQR ou abaixo de Q1 − 1,5 × IQR, por segmento (o método do boxplot) |
| Q3 (percentil 75) | `insights.py`, nível C com faturamento alto | cliente C entre os 25% que mais faturam |
| Média | `insights.py` (ticket por nível, tendência de 3 meses), `monte_carlo.py` | comparar o que o cliente paga com o nível dele; últimos 3 meses contra os 3 anteriores |
| Desvio padrão | `previsao.py` | dos resíduos do modelo, para a faixa de incerteza |
| Erro médio percentual (MAPE) | `previsao.py` | média de \|previsto − real\| / \|real\| nos 3 meses escondidos; escolhe o método |
| Percentis 10, 50 e 90 | `monte_carlo.py` | o leque de resultados das 2.000 simulações |
| Proporção (Pareto) | `insights.py` | parte da receita que os 20% maiores clientes concentram |

### As 11 regras de sinais (`insights.py`)

| Regra | Tipo | Dispara quando |
|---|---|---|
| Faturamento fora do padrão | anomalia | faturamento fora de Q1 − 1,5 × IQR a Q3 + 1,5 × IQR no segmento (mínimo de 4 clientes) |
| Contrato pendente antigo | risco | contrato pendente há mais de 30 dias |
| Nível A sem contrato ativo | risco | cliente A sem nenhum contrato ativo |
| Nível C com faturamento alto | oportunidade | cliente C entre os 25% maiores faturamentos da carteira |
| Venda cruzada | oportunidade | 60% ou mais dos pares (mesmo segmento e nível, mínimo de 3) têm um serviço que o cliente não tem; até 2 por cliente |
| Concentração de receita | risco | os 20% maiores clientes somam mais de 70% da receita |
| Ticket incoerente | risco ou oportunidade | cliente A pagando menos que a média do nível B (risco); cliente C pagando mais que a média do nível A (oportunidade) |
| Dependência de consultor | risco | um consultor com mais de 40% da receita |
| Carteira parada | risco | consultor com acesso que não envia planilha há mais de 30 dias |
| Tendência | risco ou oportunidade | queda ou alta de 20% ou mais entre os últimos 3 meses e os 3 anteriores (novos contratos e receita por segmento) |
| Sinal de previsão | risco ou oportunidade | a previsão para daqui a 6 meses muda 10% ou mais frente à média dos últimos 3 meses, com erro de no máximo 20% no teste |

Os limites ficam no topo de `insights.py`, uma constante cada, com o motivo do valor.

### Fotografia diária (`fotografia.py`)

A planilha não tem datas, então o Kairós anota como a carteira estava em cada dia: receita ativa, clientes e contratos (ativos, pendentes, encerrados, novos), para a carteira inteira e por segmento, nível, consultor e cliente. A fotografia é tirada na subida do serviço e depois de cada alteração, e a do dia é sempre substituída. Com o tempo, isso vira as séries mensais dos gráficos e das previsões.

### Previsões (`previsao.py`)

Ganham previsão a receita ativa, os novos contratos e os clientes ativos da carteira, e a receita ativa de cada segmento. Para cada série:

1. **Teste com o passado:** esconde os últimos 3 meses, treina cada método com o resto e mede o erro (MAPE) nos meses escondidos.
2. **Escolha:** o método com menor erro vira o principal. Os outros também são gravados, para a tela comparar.
3. **Previsão:** 6 meses à frente, com a faixa onde o valor fica em 80% dos casos: previsto ± 1,28 × desvio dos resíduos × √(meses à frente). Receita e contagens nunca ficam negativas.

| Método | Precisa de | Bom para |
|---|---|---|
| Regressão linear (mínimos quadrados) | 6 meses | tendência média estável |
| Holt | 5 meses de treino | séries curtas com mudança de tendência |
| Holt-Winters | 24 meses de treino | séries com padrão que se repete todo ano |

### Monte Carlo (`monte_carlo.py`)

Em cada uma das 2.000 simulações, sorteia se cada evento das premissas acontece (cada cliente C sobe com a chance escolhida, cada pendente fecha...), em que mês acontece e o erro da previsão base, do tamanho dos erros do modelo no passado. O resultado traz os percentis 10, 50 e 90 de cada mês e a chance de bater a meta. A semente é fixa (42): as mesmas premissas dão sempre o mesmo resultado.

## Como rodar

O PostgreSQL precisa estar de pé (`docker compose up -d` na raiz do projeto). Este serviço sobe **antes** do backend, porque é ele quem cria as tabelas.

```bash
cd data-python
python -m venv .venv
.venv/bin/pip install -r requirements.txt       # Windows: .venv\Scripts\pip install -r requirements.txt
.venv/bin/python api.py                         # Windows: .venv\Scripts\python api.py
```

Para desenvolver, com recarga automática ao salvar: `.venv/bin/uvicorn api:app --reload --port 8000`.

Na subida o serviço:

1. recusa subir sem `KAIROS_PYTHON_CHAVE`;
2. cria as tabelas que ainda não existem (as que existem ficam como estão, com os dados);
3. coloca a referência de preços e de necessidades por segmento. Os dados de exemplo (10 clientes, contratos e 27 meses de histórico) só entram com `KAIROS_DADOS_EXEMPLO=true`; com `false` (o padrão), o que sobrou de exemplo é removido e o painel fica vazio até a planilha;
4. tira a fotografia do dia;
5. se ainda não há sinais, calcula previsões e sinais em segundo plano.

Para refazer a análise à mão, com o banco ligado: `.venv/bin/python main.py`.

### Configuração

O `config.py` lê, nesta ordem de prioridade: variável de ambiente do sistema, `data-python/.env`, `backend/.env` e o padrão abaixo. Em desenvolvimento basta o `backend/.env` (veja o [README geral](../README.md#0-segredos-uma-vez)); para separar, copie `.env.example` para `.env`.

| Variável | Padrão | Para quê |
|---|---|---|
| `KAIROS_PYTHON_CHAVE` | | Obrigatória. Chave que o backend manda em `X-Chave-Servico` |
| `DB_URL` | `jdbc:postgresql://localhost:5432/kairos` | Banco. Aceita o formato do Java (`jdbc:postgresql://...`) e o comum (`postgresql://usuario:senha@servidor/kairos`, que o Render entrega); `banco.py` converte os dois para `postgresql+psycopg://` |
| `DB_USER`, `DB_PASSWORD` | `kairos` / `kairos` | Usuário e senha do banco |
| `KAIROS_DADOS_EXEMPLO` | `false` | `true` coloca dados de demonstração quando o banco está vazio. `false` deixa o painel vazio até a planilha e remove da subida o que sobrou de exemplo (só o que está marcado como exemplo) |
| `KAIROS_HISTORICO_DEMO` | `true` | Monta 27 meses de histórico de demonstração a partir da carteira de hoje (marcados como exemplo), para o gráfico de linha e a previsão de receita funcionarem: a planilha não traz datas e a carteira só acumula uma fotografia por dia. O Painel avisa "até tal mês, o histórico é de demonstração", e os meses reais valem mais que os de demonstração. `false` desliga e apaga esse histórico |
| `HOST` | `127.0.0.1` | Endereço em que o serviço escuta (`0.0.0.0` no Docker) |
| `PORT` | `8000` | Porta |

### Testes

```bash
.venv/bin/python teste_servico.py       # FastAPI de ponta a ponta num SQLite temporário: chave, health, /docs, lote, descartes, estatística
.venv/bin/python teste_insights.py      # regras de sinais com carteiras montadas no teste
.venv/bin/python teste_previsao.py      # métodos, teste com o passado e escolha
.venv/bin/python teste_monte_carlo.py   # simulações, percentis e semente fixa
```

Cada um imprime `ok`, ou para no primeiro `assert` que falhar. Nenhum precisa do PostgreSQL nem do backend.
