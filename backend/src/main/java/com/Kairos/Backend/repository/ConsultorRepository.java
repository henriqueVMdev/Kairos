package com.Kairos.Backend.repository;

import java.util.Optional;

import com.Kairos.Backend.model.Consultor;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsultorRepository extends JpaRepository<Consultor, Integer> {

    // findFirstBy...OrderByIdAsc -> o consultor de menor id (o primeiro cadastrado).
    // Reserva do envio de planilha: usado só quando o usuário logado não está ligado a um consultor.
    Optional<Consultor> findFirstByOrderByIdAsc();

    // "Consultor responsável" da planilha: acha pelo nome, sem diferenciar maiúsculas.
    Optional<Consultor> findFirstByNomeIgnoreCase(String nome);
}
