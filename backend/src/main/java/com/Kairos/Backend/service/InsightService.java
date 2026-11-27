package com.Kairos.Backend.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.InsightDTO;
import com.Kairos.Backend.model.Insights;
import com.Kairos.Backend.repository.InsightsRepository;
import com.fasterxml.jackson.databind.JsonNode;

// Sinais (insights). Quem calcula e grava é o Python (data-python/insights.py); aqui só leitura
// e o pedido de recálculo (botão "Recalcular sinais").
@Service
public class InsightService {

    private final InsightsRepository repository;
    private final PythonCliente python;

    public InsightService(InsightsRepository repository, PythonCliente python){
        this.repository = repository;
        this.python = python;
    }

    public Insights buscaIdInsight(int id){
        return repository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Insight " + id + " não encontrado."));
    }

    // Lista em formato DTO, do mais recente para o mais antigo.
    // @Transactional(readOnly = true): mantém a conexão aberta enquanto o DTO lê cliente e contrato de cada insight.
    @Transactional(readOnly = true)
    public List<InsightDTO> buscaInsights(){
        return repository.findAllByOrderByDataGeracaoDescIdDesc().stream()
            .map(InsightDTO::de)      // InsightDTO::de = "para cada insight, chame InsightDTO.de(insight)"
            .toList();
    }

    // POST /api/insights/recalcular: o Python tira a fotografia do dia, refaz as previsões e as 11 regras,
    // e responde { "gravados": N, "previsoes": M, ... } quando termina.
    public JsonNode recalcular(){
        return python.post("/analise/recalcular", null, JsonNode.class);
    }

    // GET /api/analise/estatisticas: média, mediana, desvio padrão, amplitude, CV e quartis (data-python/analise.py).
    public JsonNode estatisticas(){
        return python.get("/analise/estatisticas");
    }
}
