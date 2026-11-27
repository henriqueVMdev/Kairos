package com.Kairos.Backend.model;

import java.time.LocalDate;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

// Registro de um atendimento ao cliente: o que foi conversado, o próximo passo combinado e
// quando retornar. Os retornos aparecem no Painel ("Retornos") até serem marcados como feitos.
// @Immutable: o Hibernate trata esta entidade como SOMENTE LEITURA (nunca manda UPDATE).
// Quem grava esta tabela é o serviço Python; o backend só lê (ver repository/LeituraRepository).
@Immutable
@Entity
@Table(name = "atendimentos")
public class Atendimento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @ManyToOne
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @Column(nullable = false)
    private LocalDate data = LocalDate.now();

    // Quem registrou (nome do consultor ou e-mail do usuário logado).
    @Column(nullable = false)
    private String autor;

    @Column(nullable = false, length = 1000)
    private String resumo;

    private String proximoPasso;   // opcional
    private LocalDate retornoEm;   // opcional: quando voltar a falar com o cliente
    private boolean retornoFeito;  // true = o retorno já aconteceu (sai da lista do Painel)

    protected Atendimento() {}

    public Atendimento(Cliente cliente, String autor, String resumo, String proximoPasso, LocalDate retornoEm) {
        this.cliente = cliente;
        this.autor = autor;
        this.resumo = resumo;
        this.proximoPasso = proximoPasso;
        this.retornoEm = retornoEm;
    }

    public int getId() { return id; }
    public LocalDate getData() { return data; }
    public String getAutor() { return autor; }
    public String getResumo() { return resumo; }
    public String getProximoPasso() { return proximoPasso; }
    public LocalDate getRetornoEm() { return retornoEm; }
    public boolean isRetornoFeito() { return retornoFeito; }
    public void setRetornoFeito(boolean retornoFeito) { this.retornoFeito = retornoFeito; }

    // Sem "get": o Jackson não coloca o cliente inteiro no JSON (o DTO leva só id e nome).
    public Cliente cliente() { return cliente; }
}
