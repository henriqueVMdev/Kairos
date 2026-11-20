package com.Kairos.Backend.dto;

import java.util.List;

// Uma série mensal: um recorte + chave + métrica, com um ponto por mês.
// GET /api/fotografias/mensal devolve uma lista destas (usada pelo pipeline Python e pelos gráficos).
//   { "recorte": "segmento", "chave": "Indústria", "metrica": "receita_ativa",
//     "pontos": [ { "mes": "2025-01", "valor": 41000, "exemplo": true }, ... ] }
public record SerieDTO(String recorte, String chave, String metrica, List<Ponto> pontos) {

    // mes = "2025-01" (ano-mês). exemplo = o ponto veio do histórico de demonstração.
    public record Ponto(String mes, double valor, boolean exemplo) {}
}
