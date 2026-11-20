package com.Kairos.Backend.dto;

import java.time.LocalDate;

import com.Kairos.Backend.model.Insights;

// Formato de um insight no JSON da API: o insight + id e nome do cliente a que ele aponta.
public record InsightDTO(
    int id,
    String tipo,          // "anomalia", "risco" ou "oportunidade"
    String descricao,
    LocalDate dataGeracao,
    Integer clienteId,
    String clienteNome,
    Integer contratoId
) {

    public static InsightDTO de(Insights insight) {
        var cliente = insight.getCliente();
        var contrato = insight.getContrato();
        return new InsightDTO(
            insight.getId(),
            insight.getTipo(),
            insight.getDescricao(),
            insight.getDataGeracao(),
            cliente == null ? null : cliente.getId(),
            cliente == null ? null : cliente.getNome(),
            contrato == null ? null : contrato.getId()
        );
    }

    // O que o Python envia para criar um insight (sem id e sem data: o banco gera).
    public record Novo(String tipo, String descricao, Integer clienteId, Integer contratoId) {}
}
