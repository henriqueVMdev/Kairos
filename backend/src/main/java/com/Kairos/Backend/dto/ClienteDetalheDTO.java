package com.Kairos.Backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// Tudo o que a tela /clientes/:id mostra (GET /api/clientes/{id}/detalhe).
public record ClienteDetalheDTO(
    int id,
    String codigo,                   // código interno do cliente na planilha
    String nome,
    String consultor,                // consultor responsável (nome)
    String email,
    String telefone,
    String segmento,
    String nivel,
    BigDecimal faturamento,          // valor exato, quando existe
    String faixaFaturamento,         // faixa como veio da planilha
    LocalDate dataCadastro,
    boolean exemplo,                 // cliente criado pelo DadosExemplo
    PosicaoSegmento posicao,
    List<Contrato> contratos,
    List<Servico> servicosPlanilha,  // serviços contratados que vieram da planilha (sem contrato)
    List<InsightDTO> insights,
    LocalDate ultimaAnalise          // data do insight mais recente da carteira (null = análise nunca rodou)
) {

    // Faixa "Posição no segmento": um ponto por cliente do mesmo segmento.
    // valor = faturamento exato ou a referência da faixa; faixa = o texto da faixa (para os rótulos).
    public record PosicaoSegmento(BigDecimal mediana, List<Ponto> clientes) {
        public record Ponto(int id, BigDecimal valor, String faixa) {}
    }

    // Contrato com seus serviços dentro (o frontend desenha os serviços logo abaixo do contrato).
    // origem: null = cadastrado à mão; "planilha" ou "estimado" = criado pelo sistema (não editável na tela).
    public record Contrato(int id, LocalDate dataInicio, double valor, int status, String origem, List<Servico> servicos) {}

    public record Servico(int id, String categoria, String nome, String descricao) {}
}
