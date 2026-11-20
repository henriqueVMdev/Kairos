package com.Kairos.Backend.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.Kairos.Backend.model.Fotografia;

public interface FotografiaRepository extends JpaRepository<Fotografia, Integer> {

    // A fotografia do dia é substituída inteira: apaga a do dia e grava a nova.
    void deleteByData(LocalDate data);

    // Todas, em ordem de data: o service agrupa em séries mensais.
    List<Fotografia> findAllByOrderByDataAsc();

    // Já existe histórico de demonstração? (para não gerar duas vezes)
    boolean existsByExemploTrue();
}
