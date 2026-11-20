package com.Kairos.Backend.dto;

import java.time.LocalDate;

import com.Kairos.Backend.model.Contrato;

// Formato de um contrato no JSON da API (usado pelo pipeline em Python).
// Troca o objeto Cliente inteiro só pelo id e nome dele.
public record ContratoDTO(
    int id,
    Integer clienteId,
    String clienteNome,
    LocalDate dataInicio,
    double valor,
    int status            // 0 = pendente, 1 = ativo, 2 = encerrado
) {

    // Método "fábrica": converte a entidade do banco no DTO.
    // static = chamado pela classe, sem precisar de um objeto: ContratoDTO.de(contrato)
    public static ContratoDTO de(Contrato contrato) {
        var cliente = contrato.getCliente();
        return new ContratoDTO(
            contrato.getId(),
            cliente == null ? null : cliente.getId(),
            cliente == null ? null : cliente.getNome(),
            contrato.getDataInicio(),
            contrato.getValue(),
            contrato.getStatus()
        );
    }
}
