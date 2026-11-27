package com.Kairos.Backend.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.Kairos.Backend.dto.PrevisaoDTO;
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
}
