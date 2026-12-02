package com.Kairos.Backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

// Corpos (JSON) que os formulários da tela de detalhe enviam, com as regras de Bean Validation.
// Ficam juntos neste arquivo porque são pequenos e só existem para essa tela.
public final class FormulariosDTO {

    private FormulariosDTO() {} // ninguém cria objetos desta classe; ela só agrupa os records

    // POST /api/clientes  (cadastro de um cliente pela tela)
    // codigo é opcional: vazio, o Python gera um (CAD-0001...). consultorId é opcional: vazio, vale o consultor de quem está logado.
    public record NovoCliente(
        @Size(max = 255) String codigo,
        @NotBlank(message = "informe o nome") @Size(max = 255) String nome,
        @NotBlank(message = "informe o segmento") @Size(max = 255) String segmento,
        @Pattern(regexp = "\\s*([ABCabc])?\\s*", message = "use A, B ou C") String nivel,
        @Email(message = "e-mail inválido, use o formato nome@dominio.com") @Size(max = 255) String email,
        @Size(max = 40) String telefone,
        @PositiveOrZero(message = "não pode ser negativo") BigDecimal faturamento,
        @Size(max = 255) String faixaFaturamento,
        @Positive Integer consultorId) {

        // O que o Python recebe: os mesmos campos, com o consultor já decidido pelo backend.
        public NovoCliente comConsultor(Integer id) {
            return new NovoCliente(codigo, nome, segmento, nivel, email, telefone, faturamento, faixaFaturamento, id);
        }
    }

    // PUT /api/clientes/{id}
    public record EdicaoCliente(
        @NotBlank(message = "informe o nome") @Size(max = 255) String nome,
        @Email(message = "e-mail inválido, use o formato nome@dominio.com") @Size(max = 255) String email,
        @Size(max = 40) String telefone,
        @NotBlank(message = "informe o segmento") @Size(max = 255) String segmento,
        @Pattern(regexp = "\\s*([ABCabc])?\\s*", message = "use A, B ou C") String nivel,
        @PositiveOrZero(message = "não pode ser negativo") BigDecimal faturamento,
        @Size(max = 255) String faixaFaturamento
    ) {}

    // POST /api/clientes/{id}/contratos
    public record NovoContrato(
        @NotNull(message = "informe o valor") @Positive(message = "informe um valor maior que zero") Double valor,
        LocalDate dataInicio,
        @Min(value = 0, message = "use 0, 1 ou 2") @Max(value = 2, message = "use 0, 1 ou 2") Integer status) {}

    // PATCH /api/contratos/{id}/status  (0 = pendente, 1 = ativo, 2 = encerrado)
    public record Status(
        @NotNull(message = "informe o novo status")
        @Min(value = 0, message = "use 0, 1 ou 2") @Max(value = 2, message = "use 0, 1 ou 2") Integer status) {}

    // POST /api/contratos/{id}/servicos
    public record NovoServico(
        @NotBlank(message = "informe a categoria") @Size(max = 255) String categoria,
        @NotBlank(message = "informe o nome") @Size(max = 255) String nome,
        @Size(max = 255) String descricao) {}
}
