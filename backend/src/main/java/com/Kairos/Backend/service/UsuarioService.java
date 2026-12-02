package com.Kairos.Backend.service;



import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.model.Consultor;
import com.Kairos.Backend.model.Role;
import com.Kairos.Backend.model.Usuario;
import com.Kairos.Backend.repository.UsuarioRepository;



@Service
public class UsuarioService {
    // Mesma mensagem para "e-mail não existe" e "senha errada": se fossem diferentes,
    // quem tenta invadir descobriria quais e-mails estão cadastrados.
    private static final String LOGIN_INVALIDO = "E-mail ou senha incorretos, tente novamente.";

    private final PasswordEncoder passwordEncoder;
    private final UsuarioRepository repository;
    private final TokenService tokenService;

    // Injeção pelo construtor: o único lugar do backend que GRAVA no banco é este service (tabela usuarios).
    public UsuarioService(UsuarioRepository repository, PasswordEncoder passwordEncoder, TokenService tokenService){
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    // O controller já conferiu o formato com Bean Validation (@Valid AuthDTO.Cadastro); as checagens daqui
    // valem também para quem chama sem passar pelo controller (UsuarioInicial).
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

    // Confere o e-mail ANTES de criar o consultor no Python, para um e-mail repetido não deixar consultor sobrando.
    public void garantirEmailLivre(String email){
        if (repository.findByEmail(normalizarEmail(email)).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "E-mail já cadastrado.");
        }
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

    // Gera o JWT que o front guarda e manda em toda requisição ("Authorization: Bearer <token>"). Ver TokenService.
    public String gerarToken(Usuario usuario){
        return tokenService.gerar(usuario);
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
