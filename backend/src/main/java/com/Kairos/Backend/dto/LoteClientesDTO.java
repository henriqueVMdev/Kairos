package com.Kairos.Backend.dto;

import java.math.BigDecimal;
import java.util.List;

// DTO = "Data Transfer Object": um objeto só para carregar dados entre o frontend e a API.
// Usamos DTO em vez da entidade (@Entity) para:
//   1. controlar exatamente o formato do JSON que entra e sai;
//   2. não expor relações do banco (que podem gerar JSON gigante ou em loop);
//   3. o frontend não conseguir mexer em campos que não deveria (id, consultor...).
//
// "record" (Java 16+) é uma classe só de dados: o Java cria sozinho construtor, getters,
// equals, hashCode e toString. Os campos são imutáveis (não têm setter).

// O que o /upload envia quando o consultor clica em "Enviar ao Kairós":
// { "nomeArquivo": "carteira.xlsx", "clientes": [ { "codigo": "1042", "consultor": "Ana Lima", ... } ] }
public record LoteClientesDTO(String nomeArquivo, List<Linha> clientes) {

    // Um cliente da planilha, já validado (e com linhas repetidas do mesmo código já juntadas) pelo frontend.
    // Colunas da planilha da empresa: consultor responsável, código do cliente, segmento, nível,
    // faixa de faturamento e serviços contratados. Nome, e-mail e telefone são opcionais.
    public record Linha(
        String codigo,
        String consultor,
        String segmento,
        String nivel,
        String faixaFaturamento,   // texto da faixa como veio ("360 mil a 4,8 milhões")
        BigDecimal faturamento,    // só quando a planilha traz um número exato
        List<String> servicos,     // "Link dedicado; Telefonia" já separado em lista
        String nome,
        String email,
        String telefone,
        BigDecimal valorMensal     // opcional: quanto o cliente paga por mês (soma das linhas dele na planilha)
    ) {}

    // Resposta do envio: quantos clientes foram criados e quantos já existiam (mesmo código) e foram atualizados.
    public record Resultado(int criados, int atualizados) {}
}
