package com.Kairos.Backend.model;
import java.time.LocalDateTime;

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
@Table(name = "Telemetria")
public class Telemetria {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;
    
    // LocalDateTime (data + hora): dois envios no mesmo dia precisam ser diferenciados no painel.
    private LocalDateTime dataUpload = LocalDateTime.now();

    @Column(nullable = false)
    private String nomeArquivo;

    @Column(nullable = false)
    private int registrosProcessados;

    @ManyToOne
    @JoinColumn(name = "Consultor_id")
    private Consultor consultor;

    private String Status;

    public Telemetria(){ }

    public int getId(){
        return id;
    }
    public void setId(int id){
        this.id = id;
    }

    public String getNomeArquivo(){
        return nomeArquivo;
    }   
    public void setNomeArquivo(String nomeArquivo){
        this.nomeArquivo = nomeArquivo;
    }    

    public LocalDateTime getDataUpload(){
        return dataUpload;
    }

    public int getRegistrosProcessados(){
        return registrosProcessados;
    }
    public void setRegistrosProcessados(int registrosProcessados){
        this.registrosProcessados = registrosProcessados;
    }

    // O campo se chama "Status" (com S maiúsculo); o getter segue o padrão Java normal.
    public String getStatus(){
        return Status;
    }
    public void setStatus(String status){
        this.Status = status;
    }

    // Só setter, pelo mesmo motivo do Cliente: não levar o consultor inteiro para o JSON.
    public void setConsultor(Consultor consultor){
        this.consultor = consultor;
    }

    // Leitura do consultor para o histórico de envios (PainelDTO.Envio.de).
    // Sem "get" no nome de propósito, como o Cliente.valorComparavel(): o Jackson só vira em JSON
    // métodos getX(), então o consultor continua fora do JSON da entidade.
    public Consultor consultor(){
        return consultor;
    }
    
}
