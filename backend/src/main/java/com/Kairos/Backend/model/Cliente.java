package com.Kairos.Backend.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

// @Immutable: o Hibernate trata esta entidade como SOMENTE LEITURA (nunca manda UPDATE).
// Quem grava esta tabela é o serviço Python; o backend só lê (ver repository/LeituraRepository).
@Immutable
@Entity
@Table(name = "clientes")
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    // Código interno do cliente na planilha (coluna "Código do cliente"). É o que identifica o cliente:
    // reenviar a planilha atualiza pelo código em vez de criar outro cliente.
    @Column (unique = true)
    private String codigo;

    @Column (nullable = false)
    private String nome;

    @Column (nullable = false)
    private String segmento;

    // E-mail e telefone vêm da planilha enviada no /upload.
    // unique = true: o banco recusa dois clientes com o mesmo e-mail (é o que identifica o cliente no reenvio).
    @Column (unique = true)
    private String email;

    private String telefone;

    @Column (length = 1)
    private Character nivel;
    
    @Column ( precision = 15, scale = 2)
    private BigDecimal faturamento;      // valor exato, quando a planilha traz um número

    // A planilha costuma trazer FAIXA de faturamento ("360 mil a 4,8 milhões"), não um valor exato.
    // faixaFaturamento guarda o texto como veio; faixaOrdem é um número de referência calculado a partir dele
    // (calculado pelo Python na limpeza: data-python/limpeza.py, faixa_referencia), usado para ordenar faixas e comparar clientes.
    private String faixaFaturamento;
    private Double faixaOrdem;

    private LocalDate dataCadastro = LocalDate.now();

    @OneToMany (mappedBy="cliente")
    private List <Contrato> contrato = new ArrayList<>();

    @ManyToOne
    @JoinColumn (name = "Consultor_id")
    private Consultor consultor;

    @OneToMany ( mappedBy = "cliente")
    private List<Servico> servicos = new ArrayList<>();

    public Cliente(int id, String nome, String segmento, Character nivel, BigDecimal faturamento){
        setId(id);
        setNome(nome);
        setSegmento(segmento);
        setNivel(nivel);
        setFaturamento(faturamento);
    }

    protected Cliente() {}; // construtor vazio para o jpa

    public int getId(){
        return id;
    }
    public void setId(int id){
        this.id = id;
    }

    public String getNome(){
        return nome;
    }

    public void setNome(String nome){
        this.nome = nome;
    }

    public String getSegmento(){
        return segmento;
    }
    public void setSegmento(String segmento){
        this.segmento = segmento;
    }

    public Character getNivel(){
        return nivel;
    }
    public void setNivel(Character nivel){
        this.nivel = nivel;
    }

    public BigDecimal getFaturamento(){
        return faturamento;
    }
    public void setFaturamento(BigDecimal faturamento){
        this.faturamento = faturamento;
    }

    public String getEmail(){
        return email;
    }
    public void setEmail(String email){
        this.email = email;
    }

    public String getTelefone(){
        return telefone;
    }
    public void setTelefone(String telefone){
        this.telefone = telefone;
    }

    public String getCodigo(){
        return codigo;
    }
    public void setCodigo(String codigo){
        this.codigo = codigo;
    }

    public String getFaixaFaturamento(){
        return faixaFaturamento;
    }
    public void setFaixaFaturamento(String faixaFaturamento){
        this.faixaFaturamento = faixaFaturamento;
    }

    public Double getFaixaOrdem(){
        return faixaOrdem;
    }

    // Valor usado para comparar clientes: o faturamento exato se existir, senão a referência da faixa.
    // @JsonIgnore não é preciso: o nome não começa com "get", então o Jackson não o coloca no JSON.
    public Double valorComparavel(){
        if (faturamento != null) return faturamento.doubleValue();
        return faixaOrdem;
    }

    public LocalDate getDataCadastro(){
        return dataCadastro;
    }

    // O consultor responsável vem da planilha. Com o getter, o JSON do cliente leva { id, nome, area } do consultor;
    // o Consultor não tem getters das listas dele, então o JSON não entra em loop.
    public Consultor getConsultor(){
        return consultor;
    }
    public void setConsultor(Consultor consultor){
        this.consultor = consultor;
    }
}


