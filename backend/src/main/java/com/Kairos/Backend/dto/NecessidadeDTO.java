package com.Kairos.Backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// O que a tela /necessidades envia para criar ou editar uma necessidade (POST e PUT /api/necessidades).
public record NecessidadeDTO(
    @NotBlank(message = "informe o nome") @Size(max = 255) String nome,
    @NotBlank(message = "informe o segmento (ou * para todos)") @Size(max = 255) String segmento,
    @NotBlank @Pattern(regexp = "pequeno|medio|grande", message = "use pequeno, medio ou grande") String porteMinimo,
    @NotBlank @Pattern(regexp = "essencial|recomendado", message = "use essencial ou recomendado") String importancia,
    @NotBlank(message = "informe os serviços que atendem") @Size(max = 255) String atendidaPor,
    @NotBlank(message = "informe o motivo") @Size(max = 500, message = "até 500 caracteres") String motivo,
    @NotBlank(message = "informe a pergunta") @Size(max = 300, message = "até 300 caracteres") String pergunta
) {}
