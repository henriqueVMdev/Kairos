package com.Kairos.Backend.repository;

import java.util.Optional;

import com.Kairos.Backend.model.Consultor;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsultorRepository extends JpaRepository<Consultor, Integer> {

    // findFirstBy...OrderByIdAsc -> o consultor de menor id (o primeiro cadastrado).
    // TODO: quando o login (JWT) estiver pronto, trocar pelo consultor do usuário logado.
    Optional<Consultor> findFirstByOrderByIdAsc();

    // "Consultor responsável" da planilha: acha pelo nome, sem diferenciar maiúsculas.
    Optional<Consultor> findFirstByNomeIgnoreCase(String nome);
}
