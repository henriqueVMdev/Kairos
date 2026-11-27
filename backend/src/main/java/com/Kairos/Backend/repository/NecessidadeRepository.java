package com.Kairos.Backend.repository;

import java.util.List;

import com.Kairos.Backend.model.Necessidade;

public interface NecessidadeRepository extends LeituraRepository<Necessidade, Integer> {
    List<Necessidade> findAllByOrderBySegmentoAscIdAsc();
}
