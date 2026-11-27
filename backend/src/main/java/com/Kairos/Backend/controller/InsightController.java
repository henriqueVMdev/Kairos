package com.Kairos.Backend.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.dto.InsightDTO;
import com.Kairos.Backend.model.Insights;
import com.Kairos.Backend.service.InsightService;
import com.fasterxml.jackson.databind.JsonNode;

// Sinais e análise. Quem calcula e grava é o Python; aqui ficam a leitura e os pedidos ao Python.
// Todas as rotas da API ficam em /api/... (exigem login; regras de acesso no SecurityConfig).
@RestController
public class InsightController {

    private final InsightService service;

    public InsightController(InsightService service){
        this.service = service;
    }

    // GET /api/insights -> todos os sinais, cada um com id e nome do cliente.
    @GetMapping("/api/insights")
    public List<InsightDTO> listarinsights(){
        return service.buscaInsights();
    }

    @GetMapping("/api/insights/{id}")
    public Insights listarId(@PathVariable int id){
        return service.buscaIdInsight(id);
    }

    // POST /api/insights/recalcular -> botão "Recalcular sinais". O Python refaz previsões e sinais e responde quando termina.
    @PostMapping("/api/insights/recalcular")
    public JsonNode recalcular(){
        return service.recalcular();
    }

    // GET /api/analise/estatisticas -> média, mediana, desvio padrão, amplitude, CV e quartis
    // da receita mensal e do faturamento, na carteira e em cada segmento (data-python/analise.py).
    @GetMapping("/api/analise/estatisticas")
    public JsonNode estatisticas(){
        return service.estatisticas();
    }
}
