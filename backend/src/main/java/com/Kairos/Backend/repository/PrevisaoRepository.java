package com.Kairos.Backend.repository;

import java.util.List;

import com.Kairos.Backend.model.Previsao;

public interface PrevisaoRepository extends LeituraRepository<Previsao, Integer> {
    // Em ordem de série e de mês: a tela monta as linhas sem precisar reordenar.
    List<Previsao> findAllByOrderByRecorteAscChaveAscMetricaAscMetodoAscMesAsc();
}
