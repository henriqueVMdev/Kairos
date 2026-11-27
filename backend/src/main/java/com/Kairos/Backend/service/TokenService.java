package com.Kairos.Backend.service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.Kairos.Backend.model.Usuario;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

// Gera e confere os tokens JWT com a biblioteca JJWT.
//
// O token é um texto em 3 partes (cabeçalho.conteúdo.assinatura). Dentro do conteúdo vão os "claims":
//   sub   (subject) = quem é: o e-mail do usuário
//   scope           = o perfil (CONSULTOR ou CLIENTE); o JwtFiltro transforma em permissão ROLE_...
//   iss / iat / exp = quem emitiu, quando foi emitido e quando vence
// A assinatura (HS256 com o JWT_SECRET) garante que ninguém mudou nada: alterar um claim quebra a assinatura.
// Atenção: assinado não é criptografado. Qualquer um lê o conteúdo (jwt.io), por isso nada de senha aqui.
@Service
public class TokenService {

    // 8 horas = um dia de trabalho sem pedir a senha outra vez. Depois disso, 401 e o front volta ao /login.
    static final Duration VALIDADE = Duration.ofHours(8);
    static final String EMISSOR = "kairos";

    private final SecretKey chave;

    // Keys.hmacShaKeyFor exige pelo menos 32 bytes (256 bits, o mínimo do HS256).
    // Com JWT_SECRET curto, o backend nem sobe (WeakKeyException): melhor do que subir com chave fraca.
    public TokenService(@Value("${jwt.secret}") String segredo) {
        this.chave = Keys.hmacShaKeyFor(segredo.getBytes(StandardCharsets.UTF_8));
    }

    public String gerar(Usuario usuario) {
        Instant agora = Instant.now();
        return Jwts.builder()
            .issuer(EMISSOR)
            .subject(usuario.getEmail())
            .claim("scope", usuario.getRole().name())
            .issuedAt(Date.from(agora))
            .expiration(Date.from(agora.plus(VALIDADE)))
            .signWith(chave)            // o JJWT escolhe HS256 pelo tamanho da chave
            .compact();
    }

    // Confere assinatura, validade e emissor. Token inválido, vencido ou adulterado -> vazio.
    public Optional<Claims> ler(String token) {
        try {
            return Optional.of(Jwts.parser()
                .verifyWith(chave)
                .requireIssuer(EMISSOR)
                .build()
                .parseSignedClaims(token)
                .getPayload());
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
