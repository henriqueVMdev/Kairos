package com.Kairos.Backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.Kairos.Backend.model.EnvioCliente;

public interface EnvioClienteRepository extends LeituraRepository<EnvioCliente, EnvioCliente.Chave> {

    // Os ids dos clientes que vieram em um envio de planilha.
    @Query("SELECT e.clienteId FROM EnvioCliente e WHERE e.telemetriaId = :envioId")
    List<Integer> idsDoEnvio(@Param("envioId") int envioId);

    // Quantos clientes cada envio trouxe: [envioId, quantidade]. Usado na lista de planilhas do painel.
    @Query("SELECT e.telemetriaId, COUNT(e) FROM EnvioCliente e GROUP BY e.telemetriaId")
    List<Object[]> contagemPorEnvio();
}
