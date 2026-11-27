package com.Kairos.Backend.model;

import java.time.LocalDate;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// "Fotografia" da carteira num dia: um número de um recorte.
// É assim que o Kairós ganha histórico: a planilha não tem datas, então o sistema anota como a
// carteira estava em cada dia (FotografiaService) e, com o tempo, isso vira série para gráfico e previsão.
//
// Formato "longo": cada linha é UM valor. Exemplos:
//   2026-11-20 | carteira  |              | receita_ativa | 84000
//   2026-11-20 | segmento  | Indústria    | clientes      | 12
//   2026-11-20 | consultor | Ana Ribeiro  | contratos_ativos | 4
// Vantagem: métrica ou recorte novo não muda a tabela, e o pandas (Python) lê esse formato direto.
//
// uniqueConstraints: o banco garante uma linha só por (dia, recorte, chave, métrica).
// @Immutable: o Hibernate trata esta entidade como SOMENTE LEITURA (nunca manda UPDATE).
// Quem grava esta tabela é o serviço Python; o backend só lê (ver repository/LeituraRepository).
@Immutable
@Entity
@Table(name = "fotografias", uniqueConstraints = @UniqueConstraint(columnNames = {"data", "recorte", "chave", "metrica"}))
public class Fotografia {

    // Recortes
    public static final String CARTEIRA = "carteira";
    public static final String SEGMENTO = "segmento";
    public static final String NIVEL = "nivel";
    public static final String CONSULTOR = "consultor";
    // Um cliente só (chave = id do cliente). Guarda só receita e contratos ativos: é o histórico
    // da ficha do cliente (/clientes/:id), e fica fora das séries da carteira (/api/fotografias/mensal).
    public static final String CLIENTE = "cliente";

    // Métricas
    public static final String CLIENTES = "clientes";
    public static final String CLIENTES_ATIVOS = "clientes_ativos";    // clientes com pelo menos um contrato ativo
    public static final String RECEITA_ATIVA = "receita_ativa";        // soma do valor MENSAL dos contratos ativos
    public static final String CONTRATOS_ATIVOS = "contratos_ativos";
    public static final String CONTRATOS_PENDENTES = "contratos_pendentes";
    public static final String CONTRATOS_ENCERRADOS = "contratos_encerrados";
    public static final String NOVOS_CONTRATOS = "novos_contratos";    // iniciados no mês da fotografia, até aquele dia

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(nullable = false)
    private LocalDate data;

    @Column(nullable = false)
    private String recorte;

    // Qual segmento, nível ou consultor. Na carteira toda é "" (texto vazio, e não null:
    // no SQL, null nunca é igual a null, e a regra de linha única deixaria passar repetidas).
    @Column(nullable = false)
    private String chave;

    @Column(nullable = false)
    private String metrica;

    private double valor;

    // true = histórico de demonstração (config/HistoricoExemplo), nunca dado real.
    private boolean exemplo;

    protected Fotografia() {}

    public Fotografia(LocalDate data, String recorte, String chave, String metrica, double valor, boolean exemplo) {
        this.data = data;
        this.recorte = recorte;
        this.chave = chave;
        this.metrica = metrica;
        this.valor = valor;
        this.exemplo = exemplo;
    }

    public int getId() { return id; }
    public LocalDate getData() { return data; }
    public String getRecorte() { return recorte; }
    public String getChave() { return chave; }
    public String getMetrica() { return metrica; }
    public double getValor() { return valor; }
    public boolean isExemplo() { return exemplo; }
}
