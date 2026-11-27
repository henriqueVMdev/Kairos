# Kairós: ciência de dados (Python)

Pipeline de análise do Kairós. Lê a carteira pela API, calcula as previsões de 6 meses, aplica as 11 regras de sinais (anomalia, risco e oportunidade) e grava o resultado de volta pela API. Também roda o Monte Carlo da tela de Cenários.

Volta para a [visão geral do projeto](../README.md).

## Stack

| Tecnologia | Para quê |
|---|---|
| Python 3.10 ou mais novo | Linguagem (o código usa a sintaxe `date \| None`) |
| pandas | Tabelas de clientes e contratos, agrupamentos, quartis, médias e séries mensais |
| NumPy (vem com o pandas) | Regressão linear, desvio padrão, percentis e sorteios do Monte Carlo |
| statsmodels | Suavização exponencial de Holt e Holt-Winters |
| `urllib` e `json` (biblioteca padrão) | Chamadas à API do backend |

### Diferenças em relação à stack de referência

| Referência | Kairós | Por quê |
|---|---|---|
| FastAPI + Uvicorn + Pydantic (serviço web) | Script executado pelo backend como processo | A análise roda quando o backend pede (depois do envio ou no botão), não fica esperando requisições. Sem servidor, não há porta aberta, processo a manter de pé nem segundo login para proteger. |
| SQLAlchemy + psycopg (acesso direto ao banco) | Lê e grava pela API do backend | Só o backend acessa o banco. O Python passa pelo mesmo login, pelas mesmas permissões e pelas mesmas validações que o frontend. |
| python-dotenv | Leitor de `.env` de 15 linhas em `config.py` | O arquivo só tem `CHAVE=valor`; uma dependência a menos para instalar. |
| SciPy | statsmodels | O Holt e o Holt-Winters estão no statsmodels; quartis, médias e percentis já vêm no pandas e no NumPy. |

## URLs

O Python não é um serviço web, então não tem health check, `/docs` nem `/redoc`. Ele roda dentro do mesmo servidor do backend e é chamado por estas rotas da API:

| Rota do backend | O que dispara |
|---|---|
| `POST /api/clientes/lote` | `main.py` depois de cada envio de planilha (desligável com `KAIROS_PIPELINE_AUTOMATICO=false`) |
| `POST /api/insights/recalcular` | `main.py` (botão "Recalcular sinais") |
| `POST /api/cenarios/monte-carlo` | `main.py monte-carlo` (botão "Simular incerteza" em Cenários) |

A documentação OpenAPI dessas rotas está no backend: http://localhost:8080/swagger-ui.html (exige token).

## Arquivos

| Arquivo | O que faz |
|---|---|
| `main.py` | Ponto de entrada: busca os dados, roda previsões e sinais e grava; ou o subcomando `monte-carlo` |
| `config.py` | Lê `API_URL`, `API_EMAIL`, `API_SENHA` (do ambiente ou do `.env`) e o `KAIROS_TOKEN` |
| `api.py` | Cliente HTTP da API: login, leituras e gravações em lote |
| `previsao.py` | Previsões de 6 meses com três métodos e escolha pelo menor erro |
| `insights.py` | As 11 regras de sinais |
| `monte_carlo.py` | 2.000 simulações dos próximos 6 meses para a tela de Cenários |
| `teste_*.py` | Testes das regras, das previsões e do Monte Carlo, com dados montados no próprio teste |
| `amostras/` | Planilhas de exemplo no formato da carteira, para testar o envio pela tela |

## Pipeline

```mermaid
flowchart TD
    B["backend: PipelinePython<br/>executa main.py com KAIROS_TOKEN"] --> M[main.py]
    C[config.py<br/>API_URL e credenciais] --> A
    M --> A1["api.py: GET clientes, contratos,<br/>serviços, consultores, séries mensais"]
    A1 --> PV["previsao.py<br/>3 métodos, teste com o passado"]
    PV --> A2["api.py: POST /previsoes/lote"]
    A2 --> IN["insights.py<br/>11 regras (2 usam as previsões)"]
    IN --> A3["api.py: POST /insights/lote"]
    A[api.py] -.-> A1 & A2 & A3
    A3 --> FIM([sinais e previsões no banco,<br/>gravados pelo backend])

    B2["backend: CenarioService<br/>premissas em JSON no stdin"] --> MC["main.py monte-carlo"]
    MC --> MCA["monte_carlo.py<br/>2.000 simulações"]
    MCA --> OUT([JSON de volta para a tela,<br/>nada é gravado])
```

### Processamento em lote

- **Leitura em lote.** Cada tabela vem numa chamada só (`GET /clientes`, `/contratos`, `/servicos/por-cliente`, `/consultores/resumo`, `/fotografias/mensal`) e vira um `DataFrame` do pandas.
- **Gravação em lote.** Todas as previsões vão num `POST /previsoes/lote` e todos os sinais num `POST /insights/lote`. O lote de sinais substitui os anteriores: a análise é refeita inteira, então um sinal que deixou de valer some.
- **Previsões antes dos sinais.** Duas regras dependem das previsões ("Previsão: receita sobe 12%...").
- **Login.** Chamado pelo backend, o Python usa o token de quem pediu a análise (`KAIROS_TOKEN`, variável de ambiente do processo). Rodando à mão, faz login com `API_EMAIL` e `API_SENHA` do `.env`.
- **Tempo limite.** O backend encerra o processo depois de 120 segundos.

## Limpeza e normalização: onde acontecem

O dado chega sujo, e isso é parte central do problema. No Kairós a limpeza acontece **antes** do Python, em duas camadas, para que nenhum dado sujo chegue ao banco:

1. **No navegador** (`frontend/src/Stores/uploadStore.js`): a planilha é lida, padronizada e conferida célula por célula, e o envio só é liberado sem nenhum erro. A lista completa de regras está em [frontend/README.md](../frontend/README.md#validação-da-planilha).
2. **No backend**: valida de novo o lote e converte a faixa de faturamento em um número de referência (`util/FaixaFaturamento.java`).

Quando os dados chegam ao Python pela API, já estão validados. Por isso o Python não reescreve nenhum dado: só converte os tipos (datas e meses) e escolhe o que entra em cada cálculo. A planilha não traz datas; as datas de contrato são registradas na ficha do cliente e chegam no formato ISO (`AAAA-MM-DD`).

### Exemplos de antes e depois

| Campo | Antes (planilha) | Depois (banco) | Onde |
|---|---|---|---|
| Segmento | `IND.`, `Industria`, `INDUSTRIA` | `Indústria` | navegador (sinônimos) |
| Segmento | `comercio` | `Comércio` | navegador (sinônimos) |
| Consultor | `ANA RIBEIRO` | `Ana Ribeiro` | navegador (nome próprio) |
| Consultor | `CARLA DA SILVA` | `Carla da Silva` | navegador (preposições `da`, `de`, `do`, `das`, `dos`, `e` minúsculas) |
| Qualquer texto | `  Telefonia   IP ` | `Telefonia IP` | navegador (espaços) |
| Nível | `b` | `B` | navegador |
| E-mail | `Ana@Empresa.COM` | `ana@empresa.com` | navegador e backend |
| Serviços | `Link dedicado; Telefonia IP` | dois serviços: `Link dedicado` e `Telefonia IP` | navegador |
| Serviços repetidos | 3 linhas do código 2001, uma por serviço | 1 cliente com 3 serviços | navegador (agrupamento por código) |
| Valor mensal | `R$ 1.800` e `"900,50"` | `1800` e `900.5` | navegador (formato brasileiro) |
| Código | `1001` (número no Excel) | `"1001"` | navegador |
| Faixa de faturamento | `Até 360 mil` | texto mantido; referência `180000` | backend (meio do intervalo) |
| Faixa de faturamento | `360 mil a 4,8 milhões` | texto mantido; referência `2580000` | backend (meio do intervalo) |
| Faixa de faturamento | `Acima de 4,8 milhões` | texto mantido; referência `7200000` | backend (1,5 × o limite) |
| Faixa de faturamento | `não informado` | referência vazia | backend |
| Data de início do contrato | `"2026-09-17"` (texto ISO vindo da API) | `date(2026, 9, 17)` | Python (`pd.to_datetime(...).dt.date` em `insights.py`) |
| Mês das séries e previsões | `"2026-11"` (ano-mês vindo da API) | `Period("2026-11", "M")` | Python (`pd.Period` em `previsao.py`): tudo vira mês para comparar meses e não dias |

### Regras de descarte

Na planilha, **nada é descartado em silêncio**: linha com erro bloqueia o envio até o consultor corrigir ou remover a linha.

No Python, cada cálculo deixa de fora o que não serve para ele, sem apagar nada:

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

Todas as fórmulas estão comentadas no código, com exemplo.

| Medida | Onde | Para quê |
|---|---|---|
| **Quartis (Q1, Q3) e IQR** | `insights.py`, anomalia de faturamento | fora do padrão = acima de Q3 + 1,5 × IQR ou abaixo de Q1 − 1,5 × IQR, por segmento (o método do boxplot) |
| **Quartil Q3 (percentil 75)** | `insights.py`, nível C com faturamento alto | cliente C entre os 25% que mais faturam na carteira |
| **Média** | `insights.py` (ticket por nível, tendência de 3 meses), `monte_carlo.py` | comparar o que o cliente paga com o nível dele; últimos 3 meses contra os 3 anteriores |
| **Desvio padrão** | `previsao.py` | dos erros (resíduos) do modelo no histórico, para a faixa de incerteza |
| **Erro médio percentual (MAPE)** | `previsao.py` | média de \|previsto − real\| / \|real\| nos 3 meses escondidos; escolhe o método |
| **Regressão linear (mínimos quadrados)** | `previsao.py` | a reta que passa mais perto dos pontos |
| **Holt e Holt-Winters** | `previsao.py` | suavização exponencial com tendência e, com 24 meses ou mais, sazonalidade de 12 meses |
| **Faixa de 80%** | `previsao.py` | previsto ± 1,28 × desvio dos resíduos × √(meses à frente) |
| **Percentis 10, 50 e 90** | `monte_carlo.py` | o leque de resultados das 2.000 simulações |
| **Proporção (Pareto)** | `insights.py` | parte da receita que os 20% maiores clientes concentram |
| **Mediana, mínimo e máximo (amplitude)** | backend, `ClienteAnaliseService` | régua do cliente frente aos pares na ficha; mediana em vez de média porque um cliente gigante puxaria a média |

O coeficiente de variação não é usado: as regras comparam cada cliente com o próprio grupo (quartis, média do nível), e nenhuma tela precisa medir dispersão relativa entre grupos.

### As 11 regras de sinais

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

Os limites ficam no topo de `insights.py`, um por constante, com o motivo de cada valor.

### Previsões

Ganham previsão a receita ativa, os novos contratos e os clientes ativos da carteira, e a receita ativa de cada segmento. Para cada uma:

1. **Teste com o passado:** esconde os últimos 3 meses, treina cada método com o resto e mede o erro (MAPE) nos meses escondidos.
2. **Escolha:** o método com menor erro vira o principal. Os outros também são gravados, para a tela comparar.
3. **Previsão:** 6 meses à frente, com a faixa onde o valor fica em 80% dos casos. Receita e contagens nunca ficam negativas.

| Método | Precisa de | Bom para |
|---|---|---|
| Regressão linear | 6 meses | tendência média estável |
| Holt | 5 meses de treino | séries curtas com mudança de tendência |
| Holt-Winters | 24 meses de treino | séries com padrão que se repete todo ano |

### Monte Carlo (Cenários)

Em cada uma das 2.000 simulações, sorteia se cada evento das premissas acontece (cada cliente C sobe com a chance escolhida, cada pendente fecha...), em que mês acontece e o erro da previsão base, do tamanho dos erros do modelo no passado. O resultado é o percentil 10, 50 e 90 de cada mês e a chance de bater a meta. A semente é fixa (42): as mesmas premissas dão sempre o mesmo resultado.

## Como rodar

```bash
cd data-python
python -m venv .venv
.venv/bin/pip install -r requirements.txt       # Windows: .venv\Scripts\pip install -r requirements.txt
```

Com isso o backend já consegue executar o pipeline. Para rodar à mão (com o backend ligado):

```bash
cp .env.example .env      # preencha API_EMAIL e API_SENHA com um usuário CONSULTOR
.venv/bin/python main.py
```

A saída mostra cada passo: quantos clientes, contratos, serviços e séries vieram da API; quantas séries ganharam previsão e com qual método; quantos sinais de cada tipo foram gerados; e quantos registros o backend gravou.

| Variável | Padrão | Para quê |
|---|---|---|
| `API_URL` | `http://localhost:8080/api` | Endereço da API |
| `API_EMAIL`, `API_SENHA` | | Login quando o pipeline roda à mão |
| `KAIROS_TOKEN` | | Token passado pelo backend (só pela variável de ambiente, nunca pelo `.env`) |

### Testes

```bash
.venv/bin/python teste_insights.py      # regras de sinais com carteiras montadas no teste
.venv/bin/python teste_previsao.py      # métodos, teste com o passado e escolha
.venv/bin/python teste_monte_carlo.py   # simulações, percentis e semente fixa
```

Cada um imprime `ok` ou para no primeiro `assert` que falhar. Não precisam do backend.
