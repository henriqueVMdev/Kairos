package com.Kairos.Backend.repository;

import java.util.List;

import com.Kairos.Backend.model.Contrato;

public interface ContratoRepository extends LeituraRepository<Contrato, Integer> {
    // "ClienteId" navega pela relação: Contrato.cliente -> Cliente.id.
    // Vira: SELECT * FROM contrato WHERE cliente_id = ? ORDER BY data_inicio DESC, id DESC
    List<Contrato> findByClienteIdOrderByDataInicioDescIdDesc(int clienteId);
    // Contratos de um cliente (todos, de qualquer origem).
    List<Contrato> findByClienteId(int clienteId);
}
