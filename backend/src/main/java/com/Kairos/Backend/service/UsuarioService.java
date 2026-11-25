package com.Kairos.Backend.service;


import java.time.Duration;
import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.model.Consultor;
import com.Kairos.Backend.model.Role;
import com.Kairos.Backend.model.Usuario;
import com.Kairos.Backend.repository.UsuarioRepository;



@Service
public class UsuarioService {
    // Quanto tempo o token vale. Depois disso a API responde 401 e o front manda para o /login de novo.
    // 8 horas = um dia de trabalho sem pedir a senha outra vez.
    private static final Duration VALIDADE_TOKEN = Duration.ofHours(8);

    // Mesma mensagem para "e-mail não existe" e "senha errada": se fossem diferentes,
    // quem tenta invadir descobriria quais e-mails estão cadastrados.
    private static final String LOGIN_INVALIDO = "E-mail ou senha incorretos, tente novamente.";

    private final PasswordEncoder passwordEncoder;
    private final UsuarioRepository repository;
    private final JwtEncoder jwtEncoder;
    public UsuarioService(UsuarioRepository repository, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder){
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
    }

    // Antes lançava IllegalArgumentException, que o Spring transforma em 500 (erro do servidor).
    // ResponseStatusException escolhe o código certo: 400 = dado inválido, 409 = já existe.
    public Usuario cadastrarUsuario(String email, String senha, Role role, Consultor consultor){
        email = normalizarEmail(email);
        if (email.isEmpty() || !email.contains("@")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um e-mail válido.");
        }
        if (senha == null || senha.length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A senha precisa ter pelo menos 8 caracteres.");
        }
        if (role == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o perfil: CONSULTOR ou CLIENTE.");
        }
        if (repository.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "E-mail já cadastrado.");
        }
        Usuario usuario = new Usuario();
        usuario.setEmail(email);
        usuario.setSenhaHash(passwordEncoder.encode(senha));
        usuario.setRole(role);
        usuario.setConsultor(consultor);
        return repository.save(usuario);
    }

    // 401 = não autenticado. O front mostra a mensagem embaixo do formulário de login.
    public Usuario loginUsuario(String email, String senha){
        Usuario usuario = repository.findByEmail(normalizarEmail(email))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, LOGIN_INVALIDO));
    if (senha == null || !passwordEncoder.matches(senha, usuario.getSenhaHash())){
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, LOGIN_INVALIDO);
    }
    return usuario;

    }

    // Gera o JWT que o front guarda e manda em toda requisição ("Authorization: Bearer <token>").
    // O token é só um texto assinado com o JWT_SECRET; dentro dele vão os "claims":
    //   sub   (subject) = quem é: o e-mail do usuário
    //   scope           = o perfil (CONSULTOR/CLIENTE); o SecurityConfig vira isso em SCOPE_CONSULTOR
    //   iat / exp       = quando foi emitido e quando vence
    // Ninguém consegue alterar um claim sem a chave: a assinatura deixaria de bater e o JwtDecoder recusa.
    // Atenção: assinado não é criptografado. Qualquer um lê o conteúdo (jwt.io), por isso nada de senha aqui.
    public String gerarToken(Usuario usuario){
        Instant agora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer("kairos")
            .issuedAt(agora)
            .expiresAt(agora.plus(VALIDADE_TOKEN))
            .subject(usuario.getEmail())
            .claim("scope", usuario.getRole().name())
            .build();
        // HS256 = HmacSHA256, o mesmo algoritmo da SecretKey do SecurityConfig.
        JwsHeader cabecalho = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(cabecalho, claims)).getTokenValue();
    }

    // O usuário logado, a partir do e-mail que veio no token (claim "sub").
    public Usuario buscarPorEmail(String email){
        return repository.findByEmail(normalizarEmail(email))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuário não encontrado."));
    }

    // " Ana@Empresa.com " e "ana@empresa.com" são o mesmo e-mail: grava e procura sempre do mesmo jeito.
    private static String normalizarEmail(String email){
        return email == null ? "" : email.trim().toLowerCase();
    }
}
