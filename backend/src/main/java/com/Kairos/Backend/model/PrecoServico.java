package com.Kairos.Backend.model;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// Preço mensal de um serviço (tela /precos). Serve para ESTIMAR a receita dos clientes que vieram
// da planilha sem valor: receita estimada = soma dos preços dos serviços que a planilha lista para ele.
// O nome é o mesmo texto que aparece na coluna "Serviços contratados" da planilha.
// @Immutable: o Hibernate trata esta entidade como SOMENTE LEITURA (nunca manda UPDATE).
// Quem grava esta tabela é o serviço Python; o backend só lê (ver repository/LeituraRepository).
@Immutable
@Entity
@Table(name = "precos_servicos")
public class PrecoServico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(nullable = false, unique = true)
    private String nome;

    @Column(nullable = false)
    private double valorMensal;

    // true = preço de demonstração (criado com os dados de exemplo), não informado pela empresa.
    private boolean exemplo;

    protected PrecoServico() {}

    public PrecoServico(String nome, double valorMensal, boolean exemplo) {
        this.nome = nome;
        this.valorMensal = valorMensal;
        this.exemplo = exemplo;
    }

    public int getId() { return id; }
    public String getNome() { return nome; }
    public double getValorMensal() { return valorMensal; }
    public void setValorMensal(double valorMensal) { this.valorMensal = valorMensal; }
    public boolean isExemplo() { return exemplo; }
    public void setExemplo(boolean exemplo) { this.exemplo = exemplo; }
}
