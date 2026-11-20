package com.Kairos.Backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

// Corpos (JSON) que os formulários da tela de detalhe enviam.
// Ficam juntos neste arquivo porque são pequenos e só existem para essa tela.
// Para usar: FormulariosDTO.EdicaoCliente, FormulariosDTO.NovoContrato, ...
public final class FormulariosDTO {

    private FormulariosDTO() {} // ninguém cria objetos desta classe; ela só agrupa os records

    // PUT /api/clientes/{id}
    public record EdicaoCliente(
        String nome, String email, String telefone, String segmento, String nivel, BigDecimal faturamento,
        String faixaFaturamento
    ) {}

    // POST /api/clientes/{id}/contratos
    public record NovoContrato(Double valor, LocalDate dataInicio, Integer status) {}

    // PATCH /api/contratos/{id}/status
    public record Status(Integer status) {}

    // POST /api/contratos/{id}/servicos
    public record NovoServico(String categoria, String nome, String descricao) {}
}
