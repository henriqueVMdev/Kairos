package com.Kairos.Backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

// Análise do negócio de um cliente (GET /api/clientes/{id}/analise).
// Quatro clientes de Indústria nível B com o MESMO faturamento (exato, 1.200.000 por ano), para as contas
// ficarem fáceis de conferir: receitas de 1.000, 2.000 e 3.000 nos pares e 500 no cliente analisado.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:teste-analise;MODE=PostgreSQL",
    "kairos.dados-exemplo=false",
    "kairos.usuario-inicial.email=ana@kairos.local",
    "kairos.usuario-inicial.senha=senha-de-teste",
})
@AutoConfigureMockMvc
class ClienteAnaliseTest {

    @Autowired MockMvc mvc;

    @Test
    void comparaComOsParesEMostraOPotencial() throws Exception {
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@kairos.local\",\"senha\":\"senha-de-teste\"}")).andReturn().getResponse().getContentAsString();
        String auth = "Bearer " + JsonPath.read(login, "$.token");

        String linha = "{\"codigo\": \"%s\", \"nome\": \"%s\", \"consultor\": \"Ana\", \"segmento\": \"Indústria\", \"nivel\": \"B\", "
            + "\"faturamento\": 1200000, \"servicos\": %s}";
        String lote = "{\"nomeArquivo\": \"x.csv\", \"clientes\": [" + String.join(",",
            linha.formatted("1", "P1", "[\"Firewall\", \"Link\"]"),
            linha.formatted("2", "P2", "[\"Firewall\", \"Link\"]"),
            linha.formatted("3", "P3", "[\"Firewall\"]"),
            linha.formatted("4", "Alvo", "[\"Link\"]")) + "]}";
        mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(lote))
            .andExpect(status().isOk());

        String resumo = mvc.perform(get("/api/clientes/resumo").header("Authorization", auth)).andReturn().getResponse().getContentAsString();
        int[] receitas = {1000, 2000, 3000, 500};
        int alvo = 0;
        for (int i = 0; i < 4; i++) {
            int id = JsonPath.<List<Integer>>read(resumo, "$[?(@.codigo == '" + (i + 1) + "')].id").get(0);
            mvc.perform(post("/api/clientes/" + id + "/contratos").header("Authorization", auth)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"valor\": " + receitas[i] + ", \"status\": 1}"))
                .andExpect(status().isCreated());
            alvo = id;
        }

        mvc.perform(get("/api/clientes/" + alvo + "/analise").header("Authorization", auth))
            .andExpect(status().isOk())
            // Resumo: 500 de 6.500 na carteira; 500 × 12 / 1.200.000 = 0,5% do faturamento; pares na mediana: 2.000 -> 2%.
            .andExpect(jsonPath("$.resumo.receitaMensal").value(500.0))
            .andExpect(jsonPath("$.resumo.participacaoCarteira").value(Matchers.closeTo(500.0 / 6500, 1e-9), Double.class))
            .andExpect(jsonPath("$.resumo.participacaoFaturamento").value(Matchers.closeTo(0.005, 1e-9), Double.class))
            .andExpect(jsonPath("$.resumo.participacaoPares").value(Matchers.closeTo(0.02, 1e-9), Double.class))
            .andExpect(jsonPath("$.resumo.faturamentoEstimado").value(false))
            // Potencial: pagar como a mediana dos pares (2% de 1,2 mi por ano = 2.000/mês) -> +1.500 por mês.
            .andExpect(jsonPath("$.resumo.potencialMensal").value(Matchers.closeTo(1500.0, 1e-6), Double.class))
            .andExpect(jsonPath("$.resumo.posicaoSegmento").value(4))
            .andExpect(jsonPath("$.resumo.clientesSegmento").value(4))
            // Pares: mesmo segmento e nível (3), régua de 500 a 3.000, mediana 2.000, 4º de 4.
            .andExpect(jsonPath("$.pares.criterio").value("Indústria · nível B"))
            .andExpect(jsonPath("$.pares.quantidade").value(3))
            .andExpect(jsonPath("$.pares.metricas[0].nome").value("Receita mensal"))
            .andExpect(jsonPath("$.pares.metricas[0].mediana").value(2000.0))
            .andExpect(jsonPath("$.pares.metricas[0].minimo").value(500.0))
            .andExpect(jsonPath("$.pares.metricas[0].maximo").value(3000.0))
            .andExpect(jsonPath("$.pares.metricas[0].posicao").value(4))
            // Mapa de serviços: Firewall (3 de 3 pares, ele não tem) vem antes de Link (2 de 3, ele tem).
            .andExpect(jsonPath("$.servicos[0].nome").value("Firewall"))
            .andExpect(jsonPath("$.servicos[0].paresComServico").value(3))
            .andExpect(jsonPath("$.servicos[0].clienteTem").value(false))
            .andExpect(jsonPath("$.servicos[1].nome").value("Link"))
            .andExpect(jsonPath("$.servicos[1].clienteTem").value(true))
            // Evolução: a fotografia de hoje já tem a receita dele e a mediana dos pares.
            .andExpect(jsonPath("$.evolucao[0].receita").value(500.0))
            .andExpect(jsonPath("$.evolucao[0].medianaPares").value(2000.0));

        mvc.perform(get("/api/clientes/99999/analise").header("Authorization", auth)).andExpect(status().isNotFound());
    }
}
