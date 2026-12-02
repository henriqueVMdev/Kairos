package com.Kairos.Backend.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

// Tudo o que a tela /painel precisa, em uma única resposta (GET /api/painel).
// Uma chamada só = a tela carrega mais rápido do que fazendo uma requisição por bloco.
// Cada record interno corresponde a um bloco do painel.
public record PainelDTO(
    boolean dadosDeExemplo,              // true se ainda há clientes de exemplo no banco
    Clientes clientes,
    List<Segmento> segmentos,
    List<Faixa> faixas,                  // clientes por faixa de faturamento, da menor para a maior
    List<SegmentoNivel> segmentosNivel,  // gráfico de colunas empilhadas: clientes de cada segmento, por nível
    List<Mes> contratosPorMes,           // gráfico de colunas: contratos iniciados nos últimos 12 meses
    Contratos contratos,
    List<ServicoContagem> servicos,
    Insights insights,
    List<Envio> envios,
    List<ClienteResumo> maioresClientes
) {

    // Bloco "Clientes por nível": total e quantos em cada nível (A, B, C).
    public record Clientes(long total, Map<String, Long> porNivel, BigDecimal faturamentoTotal) {}

    // Bloco "Faturamento por segmento".
    public record Segmento(String nome, long clientes, BigDecimal faturamento) {}

    // Uma coluna do gráfico "Clientes por segmento": quantos clientes de cada nível (A, B, C) no segmento.
    public record SegmentoNivel(String segmento, Map<String, Long> porNivel) {}

    // Uma coluna do gráfico "Contratos por mês". mes = "2026-05" (ano-mês, fácil de ordenar e formatar).
    public record Mes(String mes, long quantidade, double valor) {}

    // Bloco "Faturamento": quantos clientes em cada faixa da planilha.
    public record Faixa(String faixa, long clientes) {}

    // Bloco "Contratos": quantidade e valor somado em cada status.
    public record Contratos(long total, List<Status> porStatus) {
        public record Status(int codigo, String nome, long quantidade, double valor) {}
    }

    // Bloco "Serviços mais contratados", agrupados por categoria.
    public record ServicoContagem(String categoria, long quantidade) {}

    // Bloco "Insights": contagem por tipo + os mais recentes.
    public record Insights(Map<String, Long> porTipo, List<InsightDTO> recentes) {}

    // Bloco "Últimos envios" (vem da tabela Telemetria). Também é o formato do histórico
    // completo da tela de envio (GET /api/telemetria). consultor = quem enviou (o usuário logado).
    // clientes = quantos clientes vieram nesse envio (tabela envio_clientes); null quando não se sabe
    // (envios de antes do vínculo cliente-envio, com mais de um envio).
    public record Envio(int id, String nomeArquivo, LocalDateTime data, int registros, String status, String consultor,
                        Long clientes) {
        public static Envio de(com.Kairos.Backend.model.Telemetria t, Long clientes) {
            return new Envio(t.getId(), t.getNomeArquivo(), t.getDataUpload(), t.getRegistrosProcessados(), t.getStatus(),
                t.consultor() == null ? null : t.consultor().getNome(), clientes);
        }
    }

    // Tabela "Maiores clientes".
    public record ClienteResumo(
        int id, String codigo, String nome, String consultor, String segmento, String nivel,
        BigDecimal faturamento, String faixaFaturamento,
        long contratosAtivos, long insights,
        long sinaisCriticos,  // quantos desses insights são anomalia ou risco
        double receitaMensal, // soma do valor mensal dos contratos ativos
        Double faturamentoReferencia // faturamento exato ou, sem ele, a referência da faixa (null = sem dado)
    ) {}
}
