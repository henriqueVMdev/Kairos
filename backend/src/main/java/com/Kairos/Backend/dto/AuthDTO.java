package com.Kairos.Backend.dto;

import com.Kairos.Backend.model.Role;
import com.Kairos.Backend.model.Usuario;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

// Corpos (JSON) das rotas de autenticação (UsuarioController).
// As anotações são Bean Validation: com @Valid no controller, o Spring confere cada campo ANTES de chamar
// o service. Campo fora da regra = 400 com a mensagem escrita aqui (TratamentoDeErros).
public final class AuthDTO {

    private AuthDTO() {} // só agrupa os records

    // POST /api/auth/login  { "email": "...", "senha": "..." }
    public record Login(
        @NotBlank(message = "informe o e-mail") String email,
        @NotBlank(message = "informe a senha") String senha) {}

    // POST /api/auth/cadastro  { "email", "senha", "role": "CONSULTOR" | "CLIENTE", "consultorId": 3 }
    // consultorId é opcional: liga o novo usuário a um consultor que já existe na carteira.
    // max = 72 na senha: o BCrypt só considera os 72 primeiros bytes.
    public record Cadastro(
        @NotBlank(message = "informe o e-mail") @Email(message = "e-mail inválido") @Size(max = 255) String email,
        @NotBlank(message = "informe a senha") @Size(min = 8, max = 72, message = "a senha precisa ter de 8 a 72 caracteres") String senha,
        @NotNull(message = "informe o perfil: CONSULTOR ou CLIENTE") Role role,
        @Positive Integer consultorId) {}

    // POST /api/auth/registro  { "nome", "email", "senha" }  (aberto: o "Criar conta" da tela de login)
    // Não tem "role": quem se registra é sempre CONSULTOR, decidido no servidor.
    public record Registro(
        @NotBlank(message = "informe o nome") @Size(max = 255) String nome,
        @NotBlank(message = "informe o e-mail") @Email(message = "e-mail inválido") @Size(max = 255) String email,
        @NotBlank(message = "informe a senha") @Size(min = 8, max = 72, message = "a senha precisa ter de 8 a 72 caracteres") String senha) {}

    // Resposta do login: o token e o básico para o front mostrar quem está logado.
    // A senha (nem o hash) NUNCA volta para o front.
    public record Sessao(String token, String email, Role role, String consultor) {}

    // Resposta do cadastro: o usuário criado, sem a senha.
    public record UsuarioCriado(int id, String email, Role role, String consultor) {
        public static UsuarioCriado de(Usuario u) {
            return new UsuarioCriado(u.getId(), u.getEmail(), u.getRole(),
                u.getConsultor() == null ? null : u.getConsultor().getNome());
        }
    }
}
