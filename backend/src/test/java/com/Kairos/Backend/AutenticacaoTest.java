package com.Kairos.Backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.Kairos.Backend.model.Role;
import com.Kairos.Backend.repository.UsuarioRepository;
import com.Kairos.Backend.service.UsuarioService;
import com.jayway.jsonpath.JsonPath;

// Testa o login de ponta a ponta, com o backend de verdade rodando (SpringBootTest) e
// requisições HTTP simuladas (MockMvc), sem abrir porta nem precisar do front.
//
// properties: banco H2 em MEMÓRIA (some no fim do teste, não suja o backend/data/kairos)
// e um usuário inicial conhecido, criado pelo UsuarioInicial quando o backend sobe.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:teste-auth;MODE=PostgreSQL",
    "kairos.dados-exemplo=false",
    "kairos.usuario-inicial.email=teste@kairos.local",
    "kairos.usuario-inicial.senha=senha-de-teste",
})
@AutoConfigureMockMvc
class AutenticacaoTest {

    @Autowired MockMvc mvc;
    @Autowired UsuarioService usuarioService;
    @Autowired UsuarioRepository usuarioRepository;

    private String token(String email, String senha) throws Exception {
        String resposta = mvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return JsonPath.read(resposta, "$.token");
    }

    @Test
    void loginCertoDevolveTokenQueAbreAApi() throws Exception {
        // E-mail com maiúscula e espaço: o login normaliza.
        String token = token(" Teste@Kairos.local ", "senha-de-teste");
        mvc.perform(get("/api/painel").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());
    }

    @Test
    void senhaErradaDa401ComMensagem() throws Exception {
        mvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"teste@kairos.local\",\"senha\":\"errada\"}"))
            .andExpect(status().isUnauthorized())
            // No MockMvc a mensagem fica no "reason" do erro; no servidor de verdade o Spring
            // monta o JSON { "message": ... } pela rota /error, que é o que o front lê.
            .andExpect(status().reason("E-mail ou senha incorretos, tente novamente."));
    }

    @Test
    void apiSemTokenOuComTokenFalsoDa401() throws Exception {
        mvc.perform(get("/api/painel")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/painel").header("Authorization", "Bearer token.inventado.aqui"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void clienteSoConsulta() throws Exception {
        if (usuarioRepository.findByEmail("cliente@kairos.local").isEmpty()) {
            usuarioService.cadastrarUsuario("cliente@kairos.local", "senha-cliente", Role.CLIENTE, null);
        }
        String token = token("cliente@kairos.local", "senha-cliente");
        // GET pode
        mvc.perform(get("/api/clientes/resumo").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());
        // Simular cenário é POST, mas não grava: o CLIENTE pode. Premissa inválida = 400 (passou da segurança
        // e parou na validação, antes de chamar o Python).
        mvc.perform(post("/api/cenarios/monte-carlo").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"premissas\":{\"cParaB\":3}}"))
            .andExpect(status().isBadRequest());
        // POST não pode: 403 (logado, mas sem permissão)
        mvc.perform(post("/api/auth/cadastro").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"x@kairos.local\",\"senha\":\"12345678\",\"role\":\"CONSULTOR\"}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void consultorCadastraUsuarioEEmailRepetidoDa409() throws Exception {
        String token = token("teste@kairos.local", "senha-de-teste");
        String corpo = "{\"email\":\"novo@kairos.local\",\"senha\":\"12345678\",\"role\":\"CLIENTE\"}";
        mvc.perform(post("/api/auth/cadastro").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(corpo))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.senhaHash").doesNotExist());
        mvc.perform(post("/api/auth/cadastro").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(corpo))
            .andExpect(status().isConflict());
    }

    // CORS: o front publicado em outro endereço (VITE_API_URL) só consegue chamar a API se ela liberar a origem.
    // Antes de um POST com JSON e token, o navegador pergunta com OPTIONS ("preflight"), sem token.
    // Origem padrão liberada: http://localhost:5173 (KAIROS_CORS_ORIGENS no .env troca a lista).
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
