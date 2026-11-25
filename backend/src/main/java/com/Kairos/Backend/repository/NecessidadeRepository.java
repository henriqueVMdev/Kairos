package com.Kairos.Backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.Kairos.Backend.model.Necessidade;

public interface NecessidadeRepository extends JpaRepository<Necessidade, Integer> {

    List<Necessidade> findAllByOrderBySegmentoAscIdAsc();
}
