package com.Kairos.Backend.dto;

import java.time.LocalDate;

import com.Kairos.Backend.model.Atendimento;

// Um atendimento registrado (ficha do cliente e lista de retornos do Painel).
public record AtendimentoDTO(int id, int clienteId, String clienteNome, LocalDate data, String autor, String resumo,
                             String proximoPasso, LocalDate retornoEm, boolean retornoFeito,
                             boolean atrasado) {   // retorno com data passada e ainda não feito

    public static AtendimentoDTO de(Atendimento a) {
        boolean atrasado = !a.isRetornoFeito() && a.getRetornoEm() != null && a.getRetornoEm().isBefore(LocalDate.now());
        return new AtendimentoDTO(a.getId(), a.cliente().getId(), a.cliente().getNome(), a.getData(), a.getAutor(),
            a.getResumo(), a.getProximoPasso(), a.getRetornoEm(), a.isRetornoFeito(), atrasado);
    }

    // O que a ficha envia para registrar: POST /api/clientes/{id}/atendimentos
    public record Novo(String resumo, String proximoPasso, LocalDate retornoEm) {}
}
