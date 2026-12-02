# Planilhas de exemplo

Planilhas no formato da carteira, para testar o envio em `/upload` e ver o painel, os sinais e o painel por planilha funcionando. Cada cliente é uma linha, com os serviços separados por `;`. As colunas são as mesmas da planilha da empresa, mais as opcionais (nome, e-mail, telefone e valor mensal).

| Arquivo | Para que serve |
|---|---|
| `planilha-teste-limpa.xlsx` | Primeiro envio, sem erros |
| `planilha-teste-com-erros.xlsx` | Mostra a validação por célula e a correção na tela |
| `carteira-industria-comercio.xlsx` | 16 clientes (códigos 3001 a 3016) de indústria e comércio, consultores Ana Ribeiro e Bruno Costa |
| `carteira-servicos-tecnologia.xlsx` | 16 clientes (4001 a 4016) de serviços e tecnologia, consultores Diego Alves (novo) e Carla Mendes, com faixas de faturamento em texto |
| `atualizacao-clientes.xlsx` | Reenvia 5 clientes já existentes, com níveis, serviços e valores corrigidos, e traz 5 novos (5001 a 5005) de um consultor novo, Eduardo Pires |

## Ordem sugerida

Envie `carteira-industria-comercio`, depois `carteira-servicos-tecnologia` e por último `atualizacao-clientes`. A terceira resolve alguns dos sinais que as anteriores geraram, e mostra no painel por planilha a diferença entre clientes **criados** e **atualizados**.

## Sinais que elas geram

Simulado com o mesmo processamento do serviço Python, partindo dos 4 clientes da primeira planilha de teste.

| Depois de enviar | Sinais | O que aparece |
|---|---|---|
| `carteira-industria-comercio` | 11 (3 anomalias, 4 riscos, 4 oportunidades) | Faturamento fora do padrão (Siderúrgica Planalto, Atacadão Mercês), nível A sem contrato ativo (Supermercado Nova Era), nível A pagando menos que a média do B (Rede Mais Calçados), nível C com faturamento alto (Atacadão Mercês), venda cruzada de Firewall (Embalagens Pacífico), concentração de receita e dependência da Ana Ribeiro |
| `carteira-servicos-tecnologia` | 16 | Mais venda cruzada (Serviços nível A e B), anomalia em Tecnologia, nível C do Grupo Educacional Alfa para reclassificar |
| `atualizacao-clientes` | 15 | A Supermercado Nova Era ganha contrato e o risco de nível A some; as vendas cruzadas de Firewall corrigidas também somem; surgem novas oportunidades entre os clientes de comércio nível B |

## O que planilha não gera

- **Contrato pendente há mais de 30 dias**: a planilha cria contratos ativos. Para ver esse sinal, crie um contrato pendente com data antiga na ficha do cliente.
- **Tendência e previsão de receita**: dependem de meses de histórico, e a carteira só acumula uma fotografia por dia. Para ver os gráficos de previsão agora, suba o serviço Python com `KAIROS_DADOS_EXEMPLO=true` num banco vazio.
- **Carteira parada**: aparece quando um consultor com acesso fica mais de 30 dias sem enviar planilha.

Enviar estas planilhas em produção grava os clientes de verdade no banco do Render (os códigos 3001 em diante).
