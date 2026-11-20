package com.Kairos.Backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

// Telas de gestão: histórico de envios (telemetria) e resumo dos consultores.
// Banco em memória e só o usuário inicial (consultor "Ana Teste"), sem dados de exemplo.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:teste-gestao;MODE=PostgreSQL",
    "kairos.dados-exemplo=false",
    "kairos.usuario-inicial.email=ana@kairos.local",
    "kairos.usuario-inicial.senha=senha-de-teste",
    "kairos.usuario-inicial.nome=Ana Teste",
})
@AutoConfigureMockMvc
class GestaoTest {

    @Autowired MockMvc mvc;

    @Test
    void envioFicaNoHistoricoComQuemEnviouEResumoContaACarteira() throws Exception {
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@kairos.local\",\"senha\":\"senha-de-teste\"}"))
            .andReturn().getResponse().getContentAsString();
        String auth = "Bearer " + JsonPath.read(login, "$.token");

        // Planilha com 2 clientes do consultor "Bruno Teste" (vem pela coluna consultor), enviada pela Ana.
        mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"nomeArquivo": "carteira.xlsx", "clientes": [
                      {"codigo": "1", "nome": "X", "consultor": "Bruno Teste", "segmento": "Indústria", "nivel": "A"},
                      {"codigo": "2", "nome": "Y", "consultor": "Bruno Teste", "segmento": "Comércio", "nivel": "C"}
                    ]}"""))
            .andExpect(status().isOk());

        // O histórico diz QUEM enviou (a Ana, usuária logada), não o consultor dos clientes.
        mvc.perform(get("/api/telemetria").header("Authorization", auth))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].nomeArquivo").value("carteira.xlsx"))
            .andExpect(jsonPath("$[0].registros").value(2))
            .andExpect(jsonPath("$[0].consultor").value("Ana Teste"));

        // Resumo em ordem alfabética: Ana (tem login, enviou 1 planilha, 0 clientes), Bruno (2 clientes, sem login).
        mvc.perform(get("/api/consultores/resumo").header("Authorization", auth))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].nome").value("Ana Teste"))
            .andExpect(jsonPath("$[0].login").value("ana@kairos.local"))
            .andExpect(jsonPath("$[0].envios").value(1))
            .andExpect(jsonPath("$[1].nome").value("Bruno Teste"))
            .andExpect(jsonPath("$[1].clientes").value(2))
            .andExpect(jsonPath("$[1].porNivel.A").value(1))
            .andExpect(jsonPath("$[1].porNivel.C").value(1))
            .andExpect(jsonPath("$[1].login").doesNotExist());

        // Nome repetido (sem diferenciar maiúsculas) = 409.
        mvc.perform(post("/api/consultores").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"bruno teste\"}"))
            .andExpect(status().isConflict());
    }
}
