package com.Kairos.Backend.model;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;


// @Immutable: o Hibernate trata esta entidade como SOMENTE LEITURA (nunca manda UPDATE).
// Quem grava esta tabela é o serviço Python; o backend só lê (ver repository/LeituraRepository).
@Immutable
@Entity
@Table(name = "Servico")
public class Servico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(nullable = false)
    private String nome;

    @Column(nullable = false)
    private String categoria;
   
    @Column(nullable = false)
    private String descricao;

    @ManyToOne
    @JoinColumn (name ="Cliente_id")
    private Cliente cliente;
    
    @ManyToOne 
    @JoinColumn(name = "Contrato_id" )
    private Contrato contrato;

        public Servico(String categoria, String nome, String descricao){
        setCategoria(categoria);
        setNome(nome);
        setDescricao(descricao);
    }

    protected Servico(){};

    // Leitura do cliente para GET /api/servicos/por-cliente (ServicoService.porCliente).
    // Sem "get" no nome, como Telemetria.consultor(): o Jackson ignora, e o JSON do serviço
    // continua sem o cliente inteiro dentro.
    public Cliente cliente(){
        return cliente;
    }

    // Construtor completo, usado pelos dados de exemplo.
    public Servico(String categoria, String nome, String descricao, Cliente cliente, Contrato contrato){
        this(categoria, nome, descricao);
        this.cliente = cliente;
        this.contrato = contrato;
    }


   public int getId(){
    return id;
   }
   public void setId(int id){
    this.id = id;
   }

    public String getCategoria(){
        return categoria;
    }
    public void setCategoria(String categoria){
        this.categoria = categoria;
    }

    public String getNome(){
        return nome;
    }
    public void setNome(String nome){
        this.nome = nome;
    }

    // A API devolve ServicoDTO, então este getter não leva o contrato inteiro para o JSON do detalhe.
    public Contrato getContrato(){
        return contrato;
    }

    public String getDescricao(){
        return descricao;
    }
    public void setDescricao(String descricao){
        this.descricao = descricao;
    }

}
