package com.Kairos.Backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

import java.util.List;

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
            // >= 1 e não == 1: o outro teste desta classe usa o mesmo banco e também envia uma planilha.
            .andExpect(jsonPath("$[0].envios").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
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

    private String token() throws Exception {
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@kairos.local\",\"senha\":\"senha-de-teste\"}"))
            .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(login, "$.token");
    }

    @Test
    void excluirServicoContratoECliente() throws Exception {
        String auth = token();
        mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nomeArquivo\": \"x.csv\", \"clientes\": [{\"codigo\": \"900\", \"nome\": \"Apagável\", \"consultor\": \"Ana Teste\", \"segmento\": \"Serviços\", \"nivel\": \"B\"}]}"))
            .andExpect(status().isOk());
        String resumo = mvc.perform(get("/api/clientes/resumo").header("Authorization", auth)).andReturn().getResponse().getContentAsString();
        int clienteId = JsonPath.<List<Integer>>read(resumo, "$[?(@.codigo == '900')].id").get(0);

        // Dois contratos; o primeiro com um serviço e um sinal.
        for (int n = 0; n < 2; n++) {
            mvc.perform(post("/api/clientes/" + clienteId + "/contratos").header("Authorization", auth)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"valor\": 1000, \"status\": 1}"))
                .andExpect(status().isCreated());
        }
        String detalhe = mvc.perform(get("/api/clientes/" + clienteId + "/detalhe").header("Authorization", auth))
            .andReturn().getResponse().getContentAsString();
        List<Integer> contratos = JsonPath.read(detalhe, "$.contratos[*].id");
        int contratoId = contratos.get(0);
        mvc.perform(post("/api/contratos/" + contratoId + "/servicos").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"categoria\": \"Rede\", \"nome\": \"Link\"}"))
            .andExpect(status().isCreated());
        mvc.perform(post("/api/insights/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("[{\"tipo\": \"risco\", \"descricao\": \"teste\", \"clienteId\": " + clienteId + ", \"contratoId\": " + contratoId + "}]"))
            .andExpect(status().isOk());

        // Serviço: some do contrato.
        detalhe = mvc.perform(get("/api/clientes/" + clienteId + "/detalhe").header("Authorization", auth))
            .andReturn().getResponse().getContentAsString();
        int servicoId = JsonPath.<List<Integer>>read(detalhe, "$.contratos[*].servicos[*].id").get(0);
        mvc.perform(delete("/api/servicos/" + servicoId).header("Authorization", auth)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/servicos/" + servicoId).header("Authorization", auth)).andExpect(status().isNotFound());

        // Contrato com sinal: apaga o sinal junto; o cliente fica.
        mvc.perform(delete("/api/contratos/" + contratoId).header("Authorization", auth)).andExpect(status().isNoContent());
        mvc.perform(get("/api/clientes/" + clienteId + "/detalhe").header("Authorization", auth))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.contratos.length()").value(1));

        // Cliente com o contrato que sobrou: apaga tudo.
        mvc.perform(delete("/api/clientes/" + clienteId).header("Authorization", auth)).andExpect(status().isNoContent());
        mvc.perform(get("/api/clientes/" + clienteId).header("Authorization", auth)).andExpect(status().isNotFound());
        mvc.perform(get("/api/contratos/" + contratos.get(1)).header("Authorization", auth)).andExpect(status().isNotFound());

        // Sem token não apaga nada.
        mvc.perform(delete("/api/clientes/1")).andExpect(status().isUnauthorized());
    }

    // Planilha suja: dois clientes (códigos diferentes) com o mesmo e-mail de contato.
    // O e-mail é único no banco; sem a checagem no service, o envio inteiro virava erro 500 sem explicação.
    @Test
    void emailRepetidoNaPlanilhaDa409ComMensagem() throws Exception {
        String auth = token();
        mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"nomeArquivo": "x.csv", "clientes": [
                      {"codigo": "701", "consultor": "Ana Teste", "segmento": "Indústria", "email": "compras@empresa.com"},
                      {"codigo": "702", "consultor": "Ana Teste", "segmento": "Indústria", "email": "COMPRAS@empresa.com"}
                    ]}"""))
            .andExpect(status().isConflict())
            // No MockMvc a mensagem fica no "reason" (o corpo { message } é montado pela rota /error do servidor real).
            .andExpect(status().reason(org.hamcrest.Matchers.containsString("702")));

        // Reenviar o mesmo cliente com o mesmo e-mail não é conflito (é ele mesmo).
        for (int n = 0; n < 2; n++) {
            mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"clientes\": [{\"codigo\": \"703\", \"consultor\": \"Ana Teste\", \"segmento\": \"Serviços\", \"email\": \"ti@outra.com\"}]}"))
                .andExpect(status().isOk());
        }
    }
}
