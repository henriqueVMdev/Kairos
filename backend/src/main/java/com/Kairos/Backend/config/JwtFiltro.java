package com.Kairos.Backend.config;

import java.io.IOException;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.Kairos.Backend.service.TokenService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Filtro que roda em TODA requisição, antes dos controllers (OncePerRequestFilter = uma vez por requisição).
//
// Lê o cabeçalho "Authorization: Bearer <token>", confere o token (TokenService) e, se estiver certo,
// diz ao Spring Security quem é o usuário e qual a permissão dele (ROLE_CONSULTOR ou ROLE_CLIENTE).
// Sem token ou com token inválido o filtro não faz nada: a requisição segue "anônima", e o SecurityConfig
// responde 401 se a rota exigir login.
@Component
public class JwtFiltro extends OncePerRequestFilter {

    private final TokenService tokenService;

    public JwtFiltro(TokenService tokenService) {
        this.tokenService = tokenService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain cadeia)
            throws ServletException, IOException {
        String cabecalho = request.getHeader("Authorization");
        if (cabecalho != null && cabecalho.startsWith("Bearer ")) {
            tokenService.ler(cabecalho.substring("Bearer ".length())).ifPresent(claims -> {
                // principal = o e-mail (claim "sub"). Os controllers recebem com @AuthenticationPrincipal String email.
                var autenticacao = new UsernamePasswordAuthenticationToken(claims.getSubject(), null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + claims.get("scope", String.class))));
                SecurityContextHolder.getContext().setAuthentication(autenticacao);
            });
        }
        cadeia.doFilter(request, response);
    }
}
