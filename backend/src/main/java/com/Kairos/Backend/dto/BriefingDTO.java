package com.Kairos.Backend.dto;

import java.time.LocalDate;
import java.util.List;

// Briefing do atendimento (GET /api/clientes/{id}/briefing): o negócio do cliente em poucas linhas,
// o que ele precisa de telecom (e o que falta, como risco para a operação dele) e um roteiro para
// a próxima conversa. Ver BriefingService.
public record BriefingDTO(Perfil perfil, List<Necessidade> necessidades, int essenciaisFaltando, int essenciais,
                          List<Ponto> roteiro) {

    public record Perfil(
        String porte,                 // "micro", "epp", "media", "grande" ou null (sem faturamento)
        String porteNome,             // "Empresa de pequeno porte (EPP)"
        Double faturamentoAnual,      // exato ou referência da faixa
        boolean faturamentoEstimado,  // true = veio da faixa da planilha
        Double faturamentoMensal,
        String segmento,
        String nivel,
        String consultor,
        LocalDate clienteDesde,
        int mesesDeRelacionamento,
        List<String> servicos,        // o que ele contrata hoje
        String resumo                 // o perfil numa frase
    ) {}

    // Uma necessidade da referência que vale para este cliente (segmento e porte).
    public record Necessidade(
        int id, String nome, String importancia, boolean atendida,
        String servicoDoCliente,      // qual serviço dele atende (null = nenhum)
        List<String> atendidaPor,
        String motivo, String pergunta,
        Integer paresComServico, Integer totalPares,  // quantos pares têm (null = sem pares)
        boolean referenciaInicial
    ) {}

    // Um ponto do roteiro da conversa. tipo: retomar, risco, destravar, entender, oferecer, sugerir, manter.
    public record Ponto(String tipo, String titulo, String fala, String porque) {}
}
