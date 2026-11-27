package com.Kairos.Backend.repository;

import java.util.Optional;

import com.Kairos.Backend.model.Consultor;

public interface ConsultorRepository extends LeituraRepository<Consultor, Integer> {
    // Acha pelo nome, sem diferenciar maiúsculas (usuário inicial ligado ao consultor de mesmo nome).
    Optional<Consultor> findFirstByNomeIgnoreCase(String nome);
}
