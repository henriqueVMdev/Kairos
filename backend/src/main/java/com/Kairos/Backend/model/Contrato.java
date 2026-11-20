package com.Kairos.Backend.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

@Entity 
@Table(name = "Contrato")
public class Contrato {
    
    @Id
    @GeneratedValue(strategy=GenerationType.IDENTITY)
    private int id;

    private LocalDate dataInicio = LocalDate.now(); 

    // colocar data fim depois **

    // name = "valor": "value" é palavra reservada do SQL (o H2 recusa criar a coluna com esse nome).
    // O campo Java continua "value"; só o nome da coluna no banco muda.
    @Column(name = "valor", nullable = false)
    private double value;


    @Column( nullable = false)
    private int status;

    @ManyToOne 
    @JoinColumn  (name = "Cliente_id")
    private Cliente cliente;

    @OneToMany (mappedBy = "contrato")
    private List <Servico> servicos = new ArrayList<>();

    // Status do contrato: 0 = pendente, 1 = ativo, 2 = encerrado.
    public static final int PENDENTE = 0;
    public static final int ATIVO = 1;
    public static final int ENCERRADO = 2;

    public Contrato(int status){
        setStatus(status);
    }

    // Construtor completo, usado pelos dados de exemplo.
    public Contrato(Cliente cliente, double value, int status, LocalDate dataInicio){
        this.cliente = cliente;
        this.value = value;
        this.status = status;
        this.dataInicio = dataInicio;
    }

    protected Contrato(){};
    
    public int getId(){
        return id;
    }
    public void setId ( int id ){
        this.id = id;
    }

    public double getValue(){
        return value;
    }
    public void setValue(double value){
        this.value = value;
    }

    public int getStatus(){
        return status;
    }
    public void setStatus(int status){
        this.status = status;
    }

    public LocalDate getDataInicio(){
        return dataInicio;
    }

    // Atenção: com getCliente(), o Jackson colocaria o cliente inteiro no JSON do contrato.
    // Por isso a API devolve ContratoDTO (pasta dto), e não a entidade.
    public Cliente getCliente(){
        return cliente;
    }
    public void setCliente(Cliente cliente){
        this.cliente = cliente;
    }
    
}
