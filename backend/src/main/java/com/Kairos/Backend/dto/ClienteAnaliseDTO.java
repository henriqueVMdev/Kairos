package com.Kairos.Backend.dto;

import java.util.List;

// A análise do negócio de UM cliente (GET /api/clientes/{id}/analise): quanto ele rende, quanto
// ainda pode render e como se compara aos clientes parecidos com ele ("pares").
//
// Pares = clientes do mesmo segmento e do mesmo nível. Se forem menos de 3, os pares passam a ser
// o segmento inteiro (criterio diz qual foi usado).
public record ClienteAnaliseDTO(
    Resumo resumo,
    Pares pares,
    List<ServicoNosPares> servicos,
    List<Mes> evolucao
) {

    // Faixa do topo da ficha.
    public record Resumo(
        double receitaMensal,             // soma dos contratos ativos (valor mensal)
        String origemReceita,             // "contratos", "planilha" (valor da planilha) ou "estimada" (preços dos serviços)
        double participacaoCarteira,      // fração da receita da carteira inteira (0,12 = 12%)
        Double faturamento,               // faturamento anual do cliente: exato ou referência da faixa (null = sem dado)
        boolean faturamentoEstimado,      // true = veio da faixa da planilha, não de um valor exato
        Double participacaoFaturamento,   // quanto do faturamento anual dele vira receita para nós (receita × 12 / faturamento)
        Double participacaoPares,         // a mesma conta, na mediana dos pares
        double potencialMensal,           // receita a mais por mês se ele pagasse como a mediana dos pares (0 = já paga)
        int posicaoSegmento,              // 1 = maior receita do segmento
        int clientesSegmento
    ) {}

    // Comparação com os pares, métrica por métrica.
    public record Pares(String criterio, int quantidade, List<Metrica> metricas) {}

    // minimo/maximo: entre os pares E este cliente (a régua do gráfico).
    // mediana: só dos pares. posicao: 1 = o maior do grupo (pares + este cliente).
    public record Metrica(String nome, String unidade, double valor, double mediana, double minimo, double maximo,
                          int posicao, int total) {}

    // Um serviço visto pelos pares: quantos deles contratam e se este cliente tem.
    public record ServicoNosPares(String nome, int paresComServico, int totalPares, boolean clienteTem) {}

    // Receita do cliente no mês e a mediana da receita dos pares no mesmo mês (null = sem pares com dado).
    public record Mes(String mes, double receita, Double medianaPares, boolean exemplo) {}
}
