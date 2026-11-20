package com.Kairos.Backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

// Receita dos clientes da planilha: valor mensal da planilha ou estimativa pelos preços dos serviços.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:teste-receita;MODE=PostgreSQL",
    "kairos.dados-exemplo=false",
    "kairos.usuario-inicial.email=ana@kairos.local",
    "kairos.usuario-inicial.senha=senha-de-teste",
})
@AutoConfigureMockMvc
class ReceitaPlanilhaTest {

    @Autowired MockMvc mvc;
    String auth;

    double receita(String codigo) throws Exception {
        String resumo = mvc.perform(get("/api/clientes/resumo").header("Authorization", auth)).andReturn().getResponse().getContentAsString();
        return JsonPath.<List<Number>>read(resumo, "$[?(@.codigo == '" + codigo + "')].receitaMensal").get(0).doubleValue();
    }

    int id(String codigo) throws Exception {
        String resumo = mvc.perform(get("/api/clientes/resumo").header("Authorization", auth)).andReturn().getResponse().getContentAsString();
        return JsonPath.<List<Integer>>read(resumo, "$[?(@.codigo == '" + codigo + "')].id").get(0);
    }

    @Test
    void valorDaPlanilhaOuEstimativaPelosPrecos() throws Exception {
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@kairos.local\",\"senha\":\"senha-de-teste\"}")).andReturn().getResponse().getContentAsString();
        auth = "Bearer " + JsonPath.read(login, "$.token");

        // Preços antes do envio (nome escrito de outro jeito: "link dedicado" vale para "Link dedicado").
        mvc.perform(put("/api/precos").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("[{\"nome\": \"link dedicado\", \"valorMensal\": 1000}, {\"nome\": \"Firewall\", \"valorMensal\": 500}]"))
            .andExpect(status().isOk());

        String linha = "{\"codigo\": \"%s\", \"nome\": \"%s\", \"consultor\": \"Ana\", \"segmento\": \"Indústria\", \"nivel\": \"B\", \"servicos\": %s%s}";
        String lote = "{\"nomeArquivo\": \"x.csv\", \"clientes\": [" + String.join(",",
            linha.formatted("A", "Estimado", "[\"Link dedicado\", \"Firewall\"]", ""),
            linha.formatted("B", "Com valor", "[\"Link dedicado\"]", ", \"valorMensal\": 800"),
            linha.formatted("C", "Sem preço", "[\"Serviço novo\"]", "")) + "]}";
        mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(lote))
            .andExpect(status().isOk());

        assertEquals(1500.0, receita("A"));  // 1.000 + 500 pelos preços
        assertEquals(800.0, receita("B"));   // o valor da planilha vale, não os preços
        assertEquals(0.0, receita("C"));     // serviço sem preço: sem receita
        mvc.perform(get("/api/clientes/" + id("A") + "/analise").header("Authorization", auth))
            .andExpect(jsonPath("$.resumo.origemReceita").value("estimada"));
        mvc.perform(get("/api/clientes/" + id("B") + "/analise").header("Authorization", auth))
            .andExpect(jsonPath("$.resumo.origemReceita").value("planilha"));

        // Tabela: o serviço sem preço vem primeiro (é o que falta preencher).
        mvc.perform(get("/api/precos").header("Authorization", auth))
            .andExpect(jsonPath("$[0].nome").value("Serviço novo"))
            .andExpect(jsonPath("$[0].valorMensal").doesNotExist());

        // Preço mudou: a estimativa acompanha; o valor da planilha não.
        mvc.perform(put("/api/precos").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("[{\"nome\": \"Link dedicado\", \"valorMensal\": 2000}, {\"nome\": \"Serviço novo\", \"valorMensal\": 300}]"))
            .andExpect(status().isOk());
        assertEquals(2500.0, receita("A"));
        assertEquals(800.0, receita("B"));
        assertEquals(300.0, receita("C"));

        // Contrato automático não é editado na tela.
        String detalhe = mvc.perform(get("/api/clientes/" + id("B") + "/detalhe").header("Authorization", auth)).andReturn().getResponse().getContentAsString();
        int automatico = JsonPath.<List<Integer>>read(detalhe, "$.contratos[?(@.origem == 'planilha')].id").get(0);
        mvc.perform(patch("/api/contratos/" + automatico + "/status").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\": 2}"))
            .andExpect(status().isBadRequest());

        // Contrato à mão: a partir dele, a receita do cliente vem dos contratos (a estimativa sai).
        mvc.perform(post("/api/clientes/" + id("A") + "/contratos").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"valor\": 100, \"status\": 1}"))
            .andExpect(status().isCreated());
        assertEquals(100.0, receita("A"));

        // Contratos iniciados no mês: só o cadastrado à mão (os automáticos não são vendas novas).
        String painel = mvc.perform(get("/api/painel").header("Authorization", auth)).andReturn().getResponse().getContentAsString();
        assertEquals(1, JsonPath.<Integer>read(painel, "$.contratosPorMes[11].quantidade"));
    }
}
