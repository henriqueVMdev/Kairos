package com.Kairos.Backend.repository;

import java.util.List;

import com.Kairos.Backend.model.Servico;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServicoRepository extends JpaRepository<Servico, Integer> {

    // Todos os serviços de vários contratos de uma vez (WHERE contrato_id IN (...)).
    // Uma consulta só, em vez de uma por contrato (o famoso problema "N+1").
    List<Servico> findByContratoIdIn(List<Integer> contratoIds);

    // Serviços que vieram da planilha: ligados ao cliente, mas sem contrato.
    List<Servico> findByClienteIdAndContratoIsNull(int clienteId);

    // Apaga os serviços da planilha de um cliente (o reenvio da planilha substitui a lista).
    // Métodos deleteBy... precisam rodar dentro de uma transação (@Transactional no service que chama).
    void deleteByClienteIdAndContratoIsNull(int clienteId);

    // Exclusão de cliente (todos os serviços dele) e de contrato (só os serviços daquele contrato).
    void deleteByClienteId(int clienteId);
    void deleteByContratoId(int contratoId);
}
