package com.Kairos.Backend.repository;

import java.util.List;

import com.Kairos.Backend.model.Servico;

public interface ServicoRepository extends LeituraRepository<Servico, Integer> {
    // Todos os serviços de vários contratos de uma vez (WHERE contrato_id IN (...)).
    // Uma consulta só, em vez de uma por contrato (o famoso problema "N+1").
    List<Servico> findByContratoIdIn(List<Integer> contratoIds);
    // Serviços que vieram da planilha: ligados ao cliente, mas sem contrato.
    List<Servico> findByClienteIdAndContratoIsNull(int clienteId);
}
