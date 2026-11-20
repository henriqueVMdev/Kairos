package com.Kairos.Backend.controller;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.dto.PrevisaoDTO;
import com.Kairos.Backend.dto.SerieDTO;
import com.Kairos.Backend.service.FotografiaService;
import com.Kairos.Backend.service.PrevisaoService;

// Séries no tempo: o histórico (fotografias) e as previsões calculadas pelo Python.
// Todas as rotas da API ficam em /api/... (exigem login; regras de acesso no SecurityConfig).
@RestController
public class SerieController {

    private final FotografiaService fotografiaService;
    private final PrevisaoService previsaoService;

    public SerieController(FotografiaService fotografiaService, PrevisaoService previsaoService) {
        this.fotografiaService = fotografiaService;
        this.previsaoService = previsaoService;
    }

    // GET /api/fotografias/mensal -> histórico mensal de todas as séries (gráficos e pipeline).
    @GetMapping("/api/fotografias/mensal")
    public List<SerieDTO> mensal() {
        return fotografiaService.mensal();
    }

    // GET /api/previsoes -> as previsões do último recálculo (todos os métodos; principal marca o escolhido).
    @GetMapping("/api/previsoes")
    public List<PrevisaoDTO> previsoes() {
        return previsaoService.listar();
    }

    // POST /api/previsoes/lote -> o pipeline Python grava as previsões novas (substitui as antigas).
    @PostMapping("/api/previsoes/lote")
    public Map<String, Integer> gravarPrevisoes(@RequestBody List<PrevisaoDTO> previsoes) {
        return Map.of("gravadas", previsaoService.substituir(previsoes));
    }
}
