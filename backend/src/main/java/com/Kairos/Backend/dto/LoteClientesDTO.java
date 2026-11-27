package com.Kairos.Backend.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

// DTO = "Data Transfer Object": um objeto só para carregar dados entre o frontend e a API.
// Usamos DTO em vez da entidade (@Entity) para:
//   1. controlar exatamente o formato do JSON que entra e sai;
//   2. não expor relações do banco (que podem gerar JSON gigante ou em loop);
//   3. o frontend não conseguir mexer em campos que não deveria (id, consultor...).
//
// "record" (Java 16+) é uma classe só de dados: o Java cria sozinho construtor, getters,
// equals, hashCode e toString. Os campos são imutáveis (não têm setter).

// O que o /upload envia quando o consultor clica em "Enviar ao Kairós" (só as linhas válidas):
// { "nomeArquivo": "carteira.xlsx", "clientes": [ { "codigo": "1042", "consultor": "Ana Lima", ... } ] }
public record LoteClientesDTO(
    @Size(max = 255) String nomeArquivo,
    // @Valid em cada linha: as regras do record Linha valem para todas. Erro aparece como "clientes[3].email".
    @NotEmpty(message = "a planilha enviada não tem clientes")
    @Size(max = 20000, message = "envie no máximo 20.000 linhas por vez")
    List<@Valid Linha> clientes) {

    // Um cliente da planilha. O frontend já validou, mas a API nunca confia só no frontend:
    // alguém pode chamar a API direto (Postman, script). Por isso as regras se repetem aqui.
    public record Linha(
        @NotBlank(message = "informe o código do cliente") @Size(max = 255) String codigo,
        @NotBlank(message = "informe o consultor responsável") @Size(max = 255) String consultor,
        @NotBlank(message = "informe o segmento") @Size(max = 255) String segmento,
        @NotBlank(message = "informe o nível") @Pattern(regexp = "\\s*[ABCabc]\\s*", message = "use A, B ou C") String nivel,
        @Size(max = 255) String faixaFaturamento,   // texto da faixa como veio ("360 mil a 4,8 milhões")
        @PositiveOrZero BigDecimal faturamento,     // só quando a planilha traz um número exato
        @Size(max = 100) List<@Size(max = 255) String> servicos,  // "Link dedicado; Telefonia" já separado em lista
        @Size(max = 255) String nome,
        @Email(message = "e-mail inválido") @Size(max = 255) String email,
        @Size(max = 40) String telefone,
        @PositiveOrZero BigDecimal valorMensal      // opcional: quanto o cliente paga por mês
    ) {}

    // O que vai para o Python: o lote + o consultor de quem enviou (descoberto pelo login, nunca pelo front).
    public record ParaPython(String nomeArquivo, Integer consultorId, List<Linha> clientes) {}

    // Uma linha (ou um campo dela) que o Python descartou na limpeza, com o motivo.
    public record Descarte(int posicao, String codigo, String motivo) {}

    // Resposta do envio: quantos clientes foram criados, quantos já existiam (mesmo código) e o que foi descartado.
    public record Resultado(int criados, int atualizados, List<Descarte> descartados) {}
}
