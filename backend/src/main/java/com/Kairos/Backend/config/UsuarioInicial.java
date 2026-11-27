package com.Kairos.Backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import com.Kairos.Backend.model.Consultor;
import com.Kairos.Backend.model.Role;
import com.Kairos.Backend.repository.ConsultorRepository;
import com.Kairos.Backend.repository.UsuarioRepository;
import com.Kairos.Backend.service.ConsultorService;
import com.Kairos.Backend.service.UsuarioService;

// Cria o PRIMEIRO usuário quando a tabela de usuários está vazia.
//
// Por que precisa: o cadastro (/api/auth/cadastro) só aceita um CONSULTOR já logado.
// Com o banco vazio ninguém está logado, então ninguém conseguiria entrar nunca ("ovo e galinha").
// Este usuário quebra o ciclo; depois dele, os outros são cadastrados pela API.
//
// E-mail, senha e nome vêm do backend/.env (KAIROS_USUARIO_EMAIL, KAIROS_USUARIO_SENHA, KAIROS_USUARIO_NOME).
// A senha NÃO tem valor padrão de propósito: um padrão no código viraria a senha de produção
// de quem esquecesse de trocar. Sem senha no .env, nada é criado e o log avisa.
@Component
public class UsuarioInicial implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(UsuarioInicial.class);

    private final UsuarioRepository usuarioRepository;
    private final ConsultorRepository consultorRepository;
    private final UsuarioService usuarioService;
    private final ConsultorService consultorService;
    private final String email;
    private final String senha;
    private final String nome;

    public UsuarioInicial(UsuarioRepository usuarioRepository, ConsultorRepository consultorRepository,
                          UsuarioService usuarioService, ConsultorService consultorService,
                          @Value("${kairos.usuario-inicial.email}") String email,
                          @Value("${kairos.usuario-inicial.senha}") String senha,
                          @Value("${kairos.usuario-inicial.nome}") String nome) {
        this.usuarioRepository = usuarioRepository;
        this.consultorRepository = consultorRepository;
        this.usuarioService = usuarioService;
        this.consultorService = consultorService;
        this.email = email;
        this.senha = senha;
        this.nome = nome;
    }

    @Override
    public void run(String... args) {
        if (usuarioRepository.count() > 0) {
            return; // já existe alguém: não mexe em nada
        }
        if (senha.isBlank()) {
            log.warn("Nenhum usuário cadastrado e KAIROS_USUARIO_SENHA vazio no backend/.env: ninguém consegue fazer login.");
            return;
        }
        // O usuário inicial é um consultor da carteira: reaproveita o consultor com esse nome, se já existir
        // (os dados de exemplo do Python criam "Ana Ribeiro", por exemplo). Se não existir, pede ao Python
        // para criar: a tabela de consultores é dele. Python fora do ar: o usuário nasce sem consultor ligado.
        Consultor consultor = consultorRepository.findFirstByNomeIgnoreCase(nome).orElseGet(() -> {
            try {
                return consultorService.criar(nome);
            } catch (RuntimeException e) {
                log.warn("Não foi possível criar o consultor {} ({}). O usuário inicial fica sem consultor.", nome, e.getMessage());
                return null;
            }
        });
        usuarioService.cadastrarUsuario(email, senha, Role.CONSULTOR, consultor);
        log.info("Usuário inicial criado: {} (consultor {})", email, consultor == null ? "nenhum" : consultor.getNome());
    }
}
