package com.Kairos.Backend.dto;

import java.time.LocalDateTime;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Formatos da tela /consultores (Gestão de Consultores).
public final class ConsultorDTO {

    private ConsultorDTO() {} // só agrupa os records

    // POST /api/consultores  { "nome": "Ana Ribeiro" }
    public record Novo(@NotBlank(message = "informe o nome do consultor") @Size(max = 255) String nome) {}

    // Uma linha da tabela: o consultor e um resumo da carteira dele.
    public record Resumo(
        int id,
        String nome,
        long clientes,
        Map<String, Long> porNivel,   // {"A": 3, "B": 2, "C": 1}
        long contratosAtivos,
        long sinaisCriticos,          // anomalias + riscos nos clientes dele
        long envios,                  // planilhas que ele enviou (Telemetria)
        LocalDateTime ultimoEnvio,    // null = nunca enviou
        String login                  // e-mail do usuário ligado a ele; null = ainda não tem acesso ao sistema
    ) {}
}
