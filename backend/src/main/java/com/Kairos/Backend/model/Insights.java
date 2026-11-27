package com.Kairos.Backend.model;
import java.time.LocalDate;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.*;


// @Immutable: o Hibernate trata esta entidade como SOMENTE LEITURA (nunca manda UPDATE).
// Quem grava esta tabela é o serviço Python; o backend só lê (ver repository/LeituraRepository).
@Immutable
@Entity
@Table(name = "Insights")
public class Insights {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(nullable = false)
    private String tipo;

    @Column(nullable = false)
    private String descricao;

    private LocalDate dataGeracao = LocalDate.now();

    @ManyToOne 
    @JoinColumn ( name = "Cliente_id")
    private Cliente cliente;
   
    @ManyToOne
    @JoinColumn ( name = "Contrato_id")
    private Contrato contrato;

    public Insights(int id, String tipo, String descricao){
        setTipo(tipo);
        setDescricao(descricao);
        setId(id);
    }

    // O JPA precisa de um construtor sem parâmetros para montar o objeto quando lê do banco.
    // Sem ele, qualquer consulta de insights quebra em tempo de execução.
    protected Insights(){};

    // Construtor usado quando o pipeline em Python envia um insight novo.
    public Insights(String tipo, String descricao, Cliente cliente, Contrato contrato){
        this.tipo = tipo;
        this.descricao = descricao;
        this.cliente = cliente;
        this.contrato = contrato;
    }
    
    public int getId(){
        return id;
    }

    public void setId(int id){
        this.id = id;
    }

    public String getTipo(){
        return tipo;
    }
    public void setTipo(String tipo){
        this.tipo = tipo;
    }

    public String getDescricao(){
        return descricao;
    }

    public LocalDate getDataGeracao(){
        return dataGeracao;
    }

    // Getters das relações: a API devolve InsightDTO, então não há risco de JSON gigante.
    public Cliente getCliente(){
        return cliente;
    }
    public Contrato getContrato(){
        return contrato;
    }
    public void setDescricao(String descricao){
        this.descricao = descricao;
    }
   
}

