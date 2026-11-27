package com.Kairos.Backend.dto;

import java.util.Map;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

// Corpo do POST /api/cenarios/monte-carlo (tela /cenarios, botão "Simular incerteza").
public final class CenarioDTO {

    private CenarioDTO() {} // só agrupa os records

    //   premissas: frações de 0 a 1 -> { "cParaB": 0.1, "bParaA": 0.05, "pendentes": 0.5, "ativar": 0.1, "perda": 0.05 }
    //   segmento:  "" = carteira toda, ou o nome de um segmento
    //   meta:      receita mensal desejada (opcional) -> a resposta traz a chance de atingir
    // As regras ficam nos TIPOS de dentro do Map: a chave precisa ser uma das cinco premissas e o valor ficar entre 0 e 1.
    public record MonteCarlo(
        @NotNull(message = "envie as premissas da simulação")
        Map<@Pattern(regexp = "cParaB|bParaA|pendentes|ativar|perda", message = "premissa desconhecida") String,
            @NotNull @DecimalMin(value = "0", message = "precisa estar entre 0 e 1")
            @DecimalMax(value = "1", message = "precisa estar entre 0 e 1") Double> premissas,
        @Size(max = 255) String segmento,
        @PositiveOrZero(message = "a meta não pode ser negativa") Double meta) {}
}
