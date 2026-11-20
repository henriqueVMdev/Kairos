package com.Kairos.Backend.dto;

import com.Kairos.Backend.model.Role;
import com.Kairos.Backend.model.Usuario;

// Corpos (JSON) das rotas de autenticação (UsuarioController).
// Mesmo padrão do FormulariosDTO: records pequenos agrupados num arquivo só.
public final class AuthDTO {

    private AuthDTO() {} // só agrupa os records

    // POST /api/auth/login  { "email": "...", "senha": "..." }
    public record Login(String email, String senha) {}

    // POST /api/auth/cadastro  { "email", "senha", "role": "CONSULTOR" | "CLIENTE", "consultorId": 3 }
    // consultorId é opcional: liga o novo usuário a um consultor que já existe na carteira.
    public record Cadastro(String email, String senha, Role role, Integer consultorId) {}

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
