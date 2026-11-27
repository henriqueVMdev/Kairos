package com.Kairos.Backend.service;

import org.springframework.stereotype.Service;

import com.Kairos.Backend.dto.CenarioDTO;
import com.fasterxml.jackson.databind.JsonNode;

// Monte Carlo dos cenários: quem calcula é o Python (data-python/monte_carlo.py). Nada é gravado.
// As premissas já chegam conferidas pelo @Valid (CenarioDTO.MonteCarlo: nomes conhecidos, valores entre 0 e 1).
@Service
public class CenarioService {

    private final PythonCliente python;

    public CenarioService(PythonCliente python) {
        this.python = python;
    }

    public JsonNode monteCarlo(CenarioDTO.MonteCarlo dados) {
        return python.post("/cenarios/monte-carlo", dados, JsonNode.class);
    }
}
