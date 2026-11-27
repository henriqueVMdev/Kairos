package com.Kairos.Backend.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;

import com.Kairos.Backend.dto.AuthDTO;
import com.Kairos.Backend.model.Consultor;
import com.Kairos.Backend.model.Usuario;
import com.Kairos.Backend.repository.ConsultorRepository;
import com.Kairos.Backend.service.UsuarioService;

@RestController
// Antes era @RequestMapping("/"). Agora as rotas de login ficam em /api/auth/...,
// junto com o resto da API (o SecurityConfig libera só o /api/auth/login).
@RequestMapping("/api/auth")
public class UsuarioController {
    private final UsuarioService service;
    private final ConsultorRepository consultorRepository;
    public UsuarioController(UsuarioService service, ConsultorRepository consultorRepository){
        this.service=service;
        this.consultorRepository = consultorRepository;
    }

    // POST /api/auth/login -> confere e-mail e senha e devolve o token.
    // Rota aberta (permitAll): quem chama ainda não tem token, é justamente aqui que ele consegue um.
    @PostMapping("/login")
    public AuthDTO.Sessao login(@Valid @RequestBody AuthDTO.Login dados){
        Usuario usuario = service.loginUsuario(dados.email(), dados.senha());
        return new AuthDTO.Sessao(
            service.gerarToken(usuario),
            usuario.getEmail(),
            usuario.getRole(),
            usuario.getConsultor() == null ? null : usuario.getConsultor().getNome());
    }

    // POST /api/auth/cadastro -> cria um usuário novo. Só um CONSULTOR logado consegue (SecurityConfig).
    // Não é cadastro aberto de propósito: se qualquer pessoa pudesse se cadastrar escolhendo o perfil,
    // bastaria mandar "role": "CONSULTOR" para ganhar acesso de edição a toda a carteira.
    @PostMapping("/cadastro")
    public ResponseEntity<AuthDTO.UsuarioCriado> cadastro(@Valid @RequestBody AuthDTO.Cadastro dados){
        Consultor consultor = null;
        if (dados.consultorId() != null) {
            consultor = consultorRepository.findById(dados.consultorId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Consultor " + dados.consultorId() + " não encontrado."));
        }
        Usuario novo = service.cadastrarUsuario(dados.email(), dados.senha(), dados.role(), consultor);
        return ResponseEntity.status(201).body(AuthDTO.UsuarioCriado.de(novo));
    }
}
