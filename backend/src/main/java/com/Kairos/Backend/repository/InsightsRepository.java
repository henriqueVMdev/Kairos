package com.Kairos.Backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.Kairos.Backend.model.Insights;

public interface InsightsRepository extends JpaRepository<Insights, Integer> {

    // Os insights mais recentes primeiro: por data de geração e, no mesmo dia, pelo id.
    List<Insights> findAllByOrderByDataGeracaoDescIdDesc();

    // Insights de um cliente só, do mais recente para o mais antigo.
    List<Insights> findByClienteIdOrderByDataGeracaoDescIdDesc(int clienteId);

    // O insight mais recente de todos: a data dele é a data da última análise.
    java.util.Optional<Insights> findFirstByOrderByDataGeracaoDesc();
}
