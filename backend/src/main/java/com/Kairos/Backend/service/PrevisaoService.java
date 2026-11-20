package com.Kairos.Backend.service;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.PrevisaoDTO;
import com.Kairos.Backend.model.Previsao;
import com.Kairos.Backend.repository.PrevisaoRepository;

@Service
public class PrevisaoService {

    private final PrevisaoRepository repository;

    public PrevisaoService(PrevisaoRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<PrevisaoDTO> listar() {
        return repository.findAllByOrderByRecorteAscChaveAscMetricaAscMetodoAscMesAsc().stream()
            .map(PrevisaoDTO::de)
            .toList();
    }

    // POST /api/previsoes/lote: o pipeline manda TODAS as previsões; as antigas saem.
    // Mesma ideia do InsightService.substituir: cada recálculo é a foto mais nova, não um acréscimo.
    // @Transactional: se uma linha vier errada, nada é apagado (rollback).
    @Transactional
    public int substituir(List<PrevisaoDTO> novas) {
        if (novas == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie a lista de previsões.");
        }
        repository.deleteAllInBatch();
        List<Previsao> entidades = novas.stream().map(PrevisaoService::paraEntidade).toList();
        repository.saveAll(entidades);
        return entidades.size();
    }

    private static Previsao paraEntidade(PrevisaoDTO p) {
        if (p.recorte() == null || p.metrica() == null || p.metodo() == null || p.mes() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Previsão sem recorte, métrica, método ou mês.");
        }
        try {
            return new Previsao(p.recorte(), p.chave() == null ? "" : p.chave(), p.metrica(), p.metodo(), p.principal(),
                p.erro(), YearMonth.parse(p.mes()).atDay(1), p.valor(), p.inferior(), p.superior());
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mês inválido: \"" + p.mes() + "\". Use o formato 2026-12.");
        }
    }
}
