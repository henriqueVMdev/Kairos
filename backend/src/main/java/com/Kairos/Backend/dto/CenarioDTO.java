package com.Kairos.Backend.dto;

import java.util.Map;

// Corpo do POST /api/cenarios/monte-carlo (tela /cenarios, botão "Simular incerteza").
public final class CenarioDTO {

    private CenarioDTO() {} // só agrupa os records

    //   premissas: frações de 0 a 1 -> { "cParaB": 0.1, "bParaA": 0.05, "pendentes": 0.5, "ativar": 0.1, "perda": 0.05 }
    //   segmento:  "" = carteira toda, ou o nome de um segmento
    //   meta:      receita mensal desejada (opcional) -> a resposta traz a chance de atingir
    public record MonteCarlo(Map<String, Double> premissas, String segmento, Double meta) {}
}
