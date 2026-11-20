package com.Kairos.Backend.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.CenarioDTO;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// Monte Carlo dos cenários: quem calcula é o Python (data-python/monte_carlo.py); aqui só
// validamos a entrada, chamamos o pipeline e devolvemos o resultado. Nada é gravado.
@Service
public class CenarioService {

    // As cinco premissas da tela /cenarios (mesmos nomes de frontend/src/lib/cenarios.js).
    static final Set<String> PREMISSAS = Set.of("cParaB", "bParaA", "pendentes", "ativar", "perda");

    private final PipelinePython pipeline;
    // JsonMapper (Jackson 3, o que o Spring Boot 4 usa): transforma objeto Java <-> texto JSON.
    private final JsonMapper json;

    public CenarioService(PipelinePython pipeline, JsonMapper json) {
        this.pipeline = pipeline;
        this.json = json;
    }

    public JsonNode monteCarlo(CenarioDTO.MonteCarlo dados, String token) {
        if (dados == null || dados.premissas() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie as premissas da simulação.");
        }
        // Validar ANTES de chamar o Python: entrada errada vira 400 com mensagem clara,
        // e não um erro confuso lá de dentro do pipeline.
        for (var e : dados.premissas().entrySet()) {
            if (!PREMISSAS.contains(e.getKey())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Premissa desconhecida: " + e.getKey() + ".");
            }
            if (e.getValue() == null || e.getValue() < 0 || e.getValue() > 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A premissa " + e.getKey() + " precisa estar entre 0 e 1.");
            }
        }
        if (dados.meta() != null && dados.meta() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A meta não pode ser negativa.");
        }

        Map<String, Object> entrada = new LinkedHashMap<>();
        entrada.put("premissas", dados.premissas());
        entrada.put("segmento", dados.segmento() == null ? "" : dados.segmento());
        entrada.put("meta", dados.meta());

        // "monte-carlo" = subcomando do main.py. As premissas vão pelo stdin, como JSON.
        String saida = pipeline.executar(token, json.writeValueAsString(entrada), "monte-carlo");
        // O resultado é a última linha que o Python escreveu (antes dela pode haver avisos).
        String[] linhas = saida.split("\\R");
        return json.readTree(linhas[linhas.length - 1]);
    }
}
