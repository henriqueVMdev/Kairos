package com.Kairos.Backend.model;

import java.time.LocalDate;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// Um mês previsto de uma série, por um método. Quem calcula é o pipeline Python
// (data-python/previsao.py); o backend só guarda e entrega para os gráficos.
//
// Cada recálculo substitui todas as previsões (POST /api/previsoes/lote).
// Para cada série existem as previsões de TODOS os métodos testados; principal = true marca
// o que o sistema escolheu (menor erro no teste). Os outros aparecem na chave "Comparar".
// @Immutable: o Hibernate trata esta entidade como SOMENTE LEITURA (nunca manda UPDATE).
// Quem grava esta tabela é o serviço Python; o backend só lê (ver repository/LeituraRepository).
@Immutable
@Entity
@Table(name = "previsoes")
public class Previsao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    // Qual série: o mesmo recorte/chave/métrica das fotografias.
    @Column(nullable = false)
    private String recorte;
    @Column(nullable = false)
    private String chave;
    @Column(nullable = false)
    private String metrica;

    @Column(nullable = false)
    private String metodo;          // "linear", "holt" ou "holt_winters"
    private boolean principal;      // o escolhido pelo sistema
    private Double erro;            // erro médio (%) do método no teste com os últimos meses conhecidos

    @Column(nullable = false)
    private LocalDate mes;          // primeiro dia do mês previsto
    private double valor;           // valor previsto
    private double inferior;        // faixa de incerteza: limite de baixo
    private double superior;        // ... e de cima

    private LocalDate geradaEm = LocalDate.now();

    protected Previsao() {}

    public Previsao(String recorte, String chave, String metrica, String metodo, boolean principal, Double erro,
                    LocalDate mes, double valor, double inferior, double superior) {
        this.recorte = recorte;
        this.chave = chave;
        this.metrica = metrica;
        this.metodo = metodo;
        this.principal = principal;
        this.erro = erro;
        this.mes = mes;
        this.valor = valor;
        this.inferior = inferior;
        this.superior = superior;
    }

    public int getId() { return id; }
    public String getRecorte() { return recorte; }
    public String getChave() { return chave; }
    public String getMetrica() { return metrica; }
    public String getMetodo() { return metodo; }
    public boolean isPrincipal() { return principal; }
    public Double getErro() { return erro; }
    public LocalDate getMes() { return mes; }
    public double getValor() { return valor; }
    public double getInferior() { return inferior; }
    public double getSuperior() { return superior; }
    public LocalDate getGeradaEm() { return geradaEm; }
}
