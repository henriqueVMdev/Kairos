package com.Kairos.Backend.dto;

import java.time.YearMonth;

import com.Kairos.Backend.model.Previsao;

// Um mês previsto no JSON da API. mes = "2026-12" (ano-mês), igual aos pontos das séries (SerieDTO).
// É o mesmo formato na ida (o Python envia em POST /api/previsoes/lote) e na volta (GET /api/previsoes).
public record PrevisaoDTO(
    String recorte, String chave, String metrica,
    String metodo, boolean principal, Double erro,
    String mes, double valor, double inferior, double superior
) {
    public static PrevisaoDTO de(Previsao p) {
        return new PrevisaoDTO(p.getRecorte(), p.getChave(), p.getMetrica(), p.getMetodo(), p.isPrincipal(), p.getErro(),
            YearMonth.from(p.getMes()).toString(), p.getValor(), p.getInferior(), p.getSuperior());
    }
}
