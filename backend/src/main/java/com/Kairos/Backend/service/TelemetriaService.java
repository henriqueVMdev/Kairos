package com.Kairos.Backend.service;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.stereotype.Service;

import com.Kairos.Backend.dto.PainelDTO;
import com.Kairos.Backend.model.Telemetria;
import com.Kairos.Backend.repository.TelemetriaRepository;

@Service
public class TelemetriaService {

    private final TelemetriaRepository repository;
    public TelemetriaService(TelemetriaRepository repository){
        this.repository = repository;
    }

    public Telemetria buscaIdTelemetria(int id){
        return repository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Envio " + id + " não encontrado."));
    }

    public List<Telemetria> buscaTelemetria(){
        return repository.findAll();
    }

    // Histórico de envios de planilha, mais recente primeiro, já com o nome de quem enviou.
    public List<PainelDTO.Envio> historico(){
        return repository.findAllByOrderByIdDesc().stream()
            .map(PainelDTO.Envio::de)   // para cada Telemetria, monta o Envio (ver PainelDTO)
            .toList();
    }

}

