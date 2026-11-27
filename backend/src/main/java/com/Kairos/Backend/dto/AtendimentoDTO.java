package com.Kairos.Backend.dto;

import java.time.LocalDate;

import com.Kairos.Backend.model.Atendimento;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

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
    public record Novo(
        @NotBlank(message = "escreva o que foi conversado") @Size(max = 1000, message = "até 1.000 caracteres") String resumo,
        @Size(max = 255, message = "até 255 caracteres") String proximoPasso,
        LocalDate retornoEm) {}

    // O que vai para o Python: o atendimento + o autor (nome do consultor logado, descoberto pelo token).
    public record ParaPython(String resumo, String proximoPasso, LocalDate retornoEm, String autor) {}

    // PATCH /api/atendimentos/{id}/retorno  { "feito": true }
    public record Retorno(@NotNull(message = "informe se o retorno foi feito") Boolean feito) {}
}
