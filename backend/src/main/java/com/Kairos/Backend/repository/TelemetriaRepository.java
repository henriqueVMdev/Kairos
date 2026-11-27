package com.Kairos.Backend.repository;

import java.util.List;

import com.Kairos.Backend.model.Telemetria;

public interface TelemetriaRepository extends LeituraRepository<Telemetria, Integer> {
    // findTop5 + OrderByIdDesc -> os 5 envios mais recentes (id maior = criado por último).
    List<Telemetria> findTop5ByOrderByIdDesc();
    // Histórico completo, do envio mais recente para o mais antigo (tela /upload).
    List<Telemetria> findAllByOrderByIdDesc();
}
