package com.Kairos.Backend.model;

import java.io.Serializable;
import java.util.Objects;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

// Quais clientes vieram em cada envio de planilha (tabela envio_clientes, gravada pelo Python em salvar_lote).
// Alimenta o painel "só desta planilha". Um cliente que aparece em dois envios tem duas linhas aqui, mas é um só
// na carteira (os dados dele são os do último envio).
// @Immutable: somente leitura, como o resto das tabelas do Python.
@Immutable
@Entity
@Table(name = "envio_clientes")
@IdClass(EnvioCliente.Chave.class)   // a chave é composta: (telemetria_id, cliente_id)
public class EnvioCliente {

    @Id
    @Column(name = "telemetria_id")
    private int telemetriaId;

    @Id
    @Column(name = "cliente_id")
    private int clienteId;

    protected EnvioCliente() {} // construtor vazio para o JPA

    public int getTelemetriaId() {
        return telemetriaId;
    }

    public int getClienteId() {
        return clienteId;
    }

    // Os campos daqui têm de ter os mesmos nomes e tipos dos @Id da entidade.
    public static class Chave implements Serializable {
        private int telemetriaId;
        private int clienteId;

        public Chave() {}

        public Chave(int telemetriaId, int clienteId) {
            this.telemetriaId = telemetriaId;
            this.clienteId = clienteId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Chave c && c.telemetriaId == telemetriaId && c.clienteId == clienteId;
        }

        @Override
        public int hashCode() {
            return Objects.hash(telemetriaId, clienteId);
        }
    }
}
