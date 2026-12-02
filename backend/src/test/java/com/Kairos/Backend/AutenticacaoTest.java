package com.Kairos.Backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.Kairos.Backend.model.Role;
import com.Kairos.Backend.repository.UsuarioRepository;
import com.Kairos.Backend.service.PythonCliente;
import com.Kairos.Backend.service.UsuarioService;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

// Login e permissões de ponta a ponta, com o backend de verdade (SpringBootTest) e requisições HTTP simuladas
// (MockMvc), sem abrir porta. Banco H2 em memória e usuário inicial teste@kairos.local (test/resources/config).
// @MockitoBean PythonCliente: o serviço Python não sobe nos testes; no lugar dele fica um dublê que não faz nada.
@SpringBootTest
@AutoConfigureMockMvc
class AutenticacaoTest {

    @Autowired MockMvc mvc;
    @Autowired UsuarioService usuarioService;
    @Autowired UsuarioRepository usuarioRepository;
    @MockitoBean PythonCliente python;

    @Test
    void loginCertoDevolveTokenQueAbreAApi() throws Exception {
        // E-mail com maiúscula e espaço: o login normaliza.
        String auth = DadosDeTeste.token(mvc, " Teste@Kairos.local ", "senha-de-teste");
        mvc.perform(get("/api/painel").header("Authorization", auth)).andExpect(status().isOk());
    }

    @Test
    void senhaErradaDa401ComMensagemNoFormatoPadrao() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"teste@kairos.local\",\"senha\":\"errada\"}"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.mensagem").value("E-mail ou senha incorretos, tente novamente."));
        // Bean Validation no login: sem senha = 400 antes de consultar o banco.
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"a@b.com\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campos.senha").value("informe a senha"));
    }

    @Test
    void semTokenTokenFalsoOuAssinadoComOutraChaveDa401() throws Exception {
        mvc.perform(get("/api/painel")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.mensagem").exists());
        mvc.perform(get("/api/painel").header("Authorization", "Bearer token.inventado.aqui"))
            .andExpect(status().isUnauthorized());
        // Token bem formado, com o perfil CONSULTOR, mas assinado com OUTRA chave: o JJWT recusa a assinatura.
        String falsificado = Jwts.builder().issuer("kairos").subject("teste@kairos.local").claim("scope", "CONSULTOR")
            .expiration(new Date(System.currentTimeMillis() + 60_000))
            .signWith(Keys.hmacShaKeyFor("outra-chave-com-mais-de-32-caracteres!!".getBytes(StandardCharsets.UTF_8)))
            .compact();
        mvc.perform(get("/api/painel").header("Authorization", "Bearer " + falsificado))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void clienteSoConsulta() throws Exception {
        if (usuarioRepository.findByEmail("cliente@kairos.local").isEmpty()) {
            usuarioService.cadastrarUsuario("cliente@kairos.local", "senha-cliente", Role.CLIENTE, null);
        }
        String auth = DadosDeTeste.token(mvc, "cliente@kairos.local", "senha-cliente");
        mvc.perform(get("/api/clientes/resumo").header("Authorization", auth)).andExpect(status().isOk());
        // Simular cenário é POST, mas não grava: o CLIENTE pode. Premissa fora de 0..1 = 400 (Bean Validation),
        // antes de chamar o Python.
        mvc.perform(post("/api/cenarios/monte-carlo").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"premissas\":{\"cParaB\":3}}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campos['premissas[cParaB]']").value("precisa estar entre 0 e 1"));
        // Gravar não pode: 403 (logado, mas sem permissão), também no formato padrão.
        mvc.perform(post("/api/auth/cadastro").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"x@kairos.local\",\"senha\":\"12345678\",\"role\":\"CONSULTOR\"}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.status").value(403));
        // Cadastrar cliente também é gravar: só CONSULTOR.
        mvc.perform(post("/api/clientes").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"X\",\"segmento\":\"Comércio\"}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void consultorCadastraUsuarioComValidacaoEEmailRepetidoDa409() throws Exception {
        String auth = DadosDeTeste.token(mvc, "teste@kairos.local", "senha-de-teste");
        String corpo = "{\"email\":\"novo@kairos.local\",\"senha\":\"12345678\",\"role\":\"CLIENTE\"}";
        mvc.perform(post("/api/auth/cadastro").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(corpo))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.senhaHash").doesNotExist());
        mvc.perform(post("/api/auth/cadastro").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(corpo))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.mensagem").value("E-mail já cadastrado."));
        // Bean Validation: e-mail sem domínio, senha curta e sem perfil, os três de uma vez.
        mvc.perform(post("/api/auth/cadastro").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"sem-arroba\",\"senha\":\"123\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campos.email").value("e-mail inválido"))
            .andExpect(jsonPath("$.campos.senha").value("a senha precisa ter de 8 a 72 caracteres"))
            .andExpect(jsonPath("$.campos.role").exists());
    }

    // CORS: o front publicado em outro endereço (VITE_API_URL) só consegue chamar a API se ela liberar a origem.
    // Antes de um POST com JSON e token, o navegador pergunta com OPTIONS ("preflight"), sem token.
    @Test
    void corsLiberaAOrigemConfiguradaERecusaAsOutras() throws Exception {
        mvc.perform(options("/api/clientes/resumo")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "authorization"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
        mvc.perform(options("/api/clientes/resumo")
                .header("Origin", "https://site-estranho.example")
                .header("Access-Control-Request-Method", "GET"))
            .andExpect(status().isForbidden());
    }
}
