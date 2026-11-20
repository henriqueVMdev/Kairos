package com.Kairos.Backend.repository;

import java.util.List;

import com.Kairos.Backend.model.Contrato;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContratoRepository extends JpaRepository<Contrato, Integer> {

    // "ClienteId" navega pela relação: Contrato.cliente -> Cliente.id.
    // Vira: SELECT * FROM contrato WHERE cliente_id = ? ORDER BY data_inicio DESC
    List<Contrato> findByClienteIdOrderByDataInicioDescIdDesc(int clienteId);

    // Contratos de um cliente (todos, de qualquer origem).
    List<Contrato> findByClienteId(int clienteId);

    // Exclusão de cliente: apaga os contratos dele (depois dos serviços e sinais que apontam para eles).
    void deleteByClienteId(int clienteId);
}
