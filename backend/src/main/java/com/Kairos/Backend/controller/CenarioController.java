package com.Kairos.Backend.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import com.Kairos.Backend.dto.CenarioDTO;
import com.Kairos.Backend.service.CenarioService;

import com.fasterxml.jackson.databind.JsonNode;

// Todas as rotas da API ficam em /api/... (exigem login; regras de acesso no SecurityConfig).
@RestController
@RequestMapping("/api/cenarios")
public class CenarioController {

    private final CenarioService service;

    public CenarioController(CenarioService service) {
        this.service = service;
    }

    // POST /api/cenarios/monte-carlo -> 2.000 simulações dos próximos 6 meses com as premissas da tela.
    // Responde com os percentis mês a mês e a chance de atingir a meta (formato em data-python/monte_carlo.py).
    // É POST porque leva um corpo com as premissas, mas não grava nada: por isso o CLIENTE também pode usar.
    @PostMapping("/monte-carlo")
    public JsonNode monteCarlo(@Valid @RequestBody CenarioDTO.MonteCarlo dados) {
        return service.monteCarlo(dados);
    }
}
