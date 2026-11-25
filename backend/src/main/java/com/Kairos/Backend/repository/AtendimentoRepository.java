package com.Kairos.Backend.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.Kairos.Backend.model.Atendimento;

public interface AtendimentoRepository extends JpaRepository<Atendimento, Integer> {

    // Histórico de um cliente, do mais recente para o mais antigo.
    List<Atendimento> findByClienteIdOrderByDataDescIdDesc(int clienteId);

    // Retornos em aberto até uma data (atrasados + próximos dias), do mais urgente ao menos urgente.
    List<Atendimento> findByRetornoFeitoFalseAndRetornoEmLessThanEqualOrderByRetornoEmAsc(LocalDate ate);

    // Exclusão do cliente: os atendimentos dele saem antes (chave estrangeira).
    void deleteByClienteId(int clienteId);
}
