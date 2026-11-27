package com.Kairos.Backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

// Tabela de preços dos serviços (tela /precos).
public final class PrecoDTO {

    private PrecoDTO() {}

    // Uma linha da tabela: preço (null = ainda sem preço), se é de exemplo e quantos clientes contratam o serviço.
    public record Linha(String nome, Double valorMensal, boolean exemplo, long clientes) {}

    // O que a tela envia para gravar: o nome e o preço (null = tirar o preço).
    public record Novo(
        @NotBlank(message = "serviço sem nome") @Size(max = 255) String nome,
        @PositiveOrZero(message = "o preço não pode ser negativo") Double valorMensal) {}
}
