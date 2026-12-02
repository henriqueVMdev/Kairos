package com.Kairos.Backend.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.stereotype.Service;

import com.Kairos.Backend.dto.PainelDTO;
import com.Kairos.Backend.model.Telemetria;
import com.Kairos.Backend.repository.EnvioClienteRepository;
import com.Kairos.Backend.repository.TelemetriaRepository;

@Service
public class TelemetriaService {

    private final TelemetriaRepository repository;
    private final EnvioClienteRepository envioClienteRepository;
    public TelemetriaService(TelemetriaRepository repository, EnvioClienteRepository envioClienteRepository){
        this.repository = repository;
        this.envioClienteRepository = envioClienteRepository;
    }

    public Telemetria buscaIdTelemetria(int id){
        return repository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Envio " + id + " não encontrado."));
    }

    public List<Telemetria> buscaTelemetria(){
        return repository.findAll();
    }

    // id do envio -> quantos clientes vieram nele. Envio sem vínculo (de antes da tabela envio_clientes) não aparece.
    static Map<Integer, Long> contagemPorEnvio(EnvioClienteRepository repo){
        Map<Integer, Long> contagem = new HashMap<>();
        for (Object[] linha : repo.contagemPorEnvio()) {
            contagem.put(((Number) linha[0]).intValue(), ((Number) linha[1]).longValue());
        }
        return contagem;
    }

    // Histórico de envios de planilha, mais recente primeiro, já com o nome de quem enviou.
    public List<PainelDTO.Envio> historico(){
        Map<Integer, Long> clientes = contagemPorEnvio(envioClienteRepository);
        return repository.findAllByOrderByIdDesc().stream()
            .map(t -> PainelDTO.Envio.de(t, clientes.get(t.getId())))   // para cada Telemetria, monta o Envio (ver PainelDTO)
            .toList();
    }

}

