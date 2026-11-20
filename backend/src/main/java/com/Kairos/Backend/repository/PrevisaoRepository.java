package com.Kairos.Backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.Kairos.Backend.model.Previsao;

public interface PrevisaoRepository extends JpaRepository<Previsao, Integer> {

    // Em ordem de série e de mês: a tela monta as linhas sem precisar reordenar.
    List<Previsao> findAllByOrderByRecorteAscChaveAscMetricaAscMetodoAscMesAsc();
}
