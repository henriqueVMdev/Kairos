package com.Kairos.Backend.model;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// Uma necessidade de telecom de um tipo de negócio: o que uma empresa daquele segmento e porte
// precisa, por que precisa, e que pergunta o consultor faz para descobrir se ela está coberta.
// É a "base de referência" do briefing do cliente (BriefingService); o consultor ajusta na tela /necessidades.
//
// Exemplo: segmento "Indústria", porte a partir de "medio", "Link de alta disponibilidade",
//          essencial, atendida por "Link dedicado", motivo "...uma queda para a produção...".
// @Immutable: o Hibernate trata esta entidade como SOMENTE LEITURA (nunca manda UPDATE).
// Quem grava esta tabela é o serviço Python; o backend só lê (ver repository/LeituraRepository).
@Immutable
@Entity
@Table(name = "necessidades")
public class Necessidade {

    // Portes, do menor para o maior (ver BriefingService.porte): a necessidade vale do porteMinimo para cima.
    public static final String PEQUENO = "pequeno";  // micro e pequena empresa (faturamento até R$ 4,8 milhões)
    public static final String MEDIO = "medio";      // média empresa (até R$ 300 milhões)
    public static final String GRANDE = "grande";    // grande empresa

    public static final String ESSENCIAL = "essencial";
    public static final String RECOMENDADO = "recomendado";

    // Segmento "*" = vale para todos os segmentos.
    public static final String TODOS = "*";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(nullable = false)
    private String nome;

    @Column(nullable = false)
    private String segmento;

    @Column(nullable = false)
    private String porteMinimo;

    @Column(nullable = false)
    private String importancia;

    // Serviços que atendem a necessidade, separados por ";" (basta o cliente ter um deles).
    // Mesmos nomes da coluna "Serviços contratados" da planilha.
    @Column(nullable = false)
    private String atendidaPor;

    // Por que importa para o NEGÓCIO do cliente (não para a venda).
    @Column(nullable = false, length = 500)
    private String motivo;

    // Pergunta para o consultor levar à conversa.
    @Column(nullable = false, length = 300)
    private String pergunta;

    // true = veio da referência inicial do Kairos (não foi escrita ou revisada pela empresa).
    private boolean referenciaInicial;

    protected Necessidade() {}

    public Necessidade(String nome, String segmento, String porteMinimo, String importancia, String atendidaPor,
                       String motivo, String pergunta, boolean referenciaInicial) {
        this.nome = nome;
        this.segmento = segmento;
        this.porteMinimo = porteMinimo;
        this.importancia = importancia;
        this.atendidaPor = atendidaPor;
        this.motivo = motivo;
        this.pergunta = pergunta;
        this.referenciaInicial = referenciaInicial;
    }

    public int getId() { return id; }
    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }
    public String getSegmento() { return segmento; }
    public void setSegmento(String segmento) { this.segmento = segmento; }
    public String getPorteMinimo() { return porteMinimo; }
    public void setPorteMinimo(String porteMinimo) { this.porteMinimo = porteMinimo; }
    public String getImportancia() { return importancia; }
    public void setImportancia(String importancia) { this.importancia = importancia; }
    public String getAtendidaPor() { return atendidaPor; }
    public void setAtendidaPor(String atendidaPor) { this.atendidaPor = atendidaPor; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public String getPergunta() { return pergunta; }
    public void setPergunta(String pergunta) { this.pergunta = pergunta; }
    public boolean isReferenciaInicial() { return referenciaInicial; }
    public void setReferenciaInicial(boolean referenciaInicial) { this.referenciaInicial = referenciaInicial; }
}
