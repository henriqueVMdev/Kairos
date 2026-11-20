package com.Kairos.Backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.Kairos.Backend.repository.FotografiaRepository;
import com.Kairos.Backend.service.FotografiaService;
import com.jayway.jsonpath.JsonPath;

// Fotografias diárias, histórico de demonstração e gravação de previsões.
class SerieTest {

    static String token(MockMvc mvc, String email, String senha) throws Exception {
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}"))
            .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(login, "$.token");
    }

    // Pontos de uma série no JSON de /api/fotografias/mensal.
    static List<Map<String, Object>> pontos(String json, String recorte, String chave, String metrica) {
        List<List<Map<String, Object>>> achadas = JsonPath.read(json,
            "$[?(@.recorte == '" + recorte + "' && @.chave == '" + chave + "' && @.metrica == '" + metrica + "')].pontos");
        assertEquals(1, achadas.size(), "série " + recorte + "/" + chave + "/" + metrica);
        return achadas.get(0);
    }

    static double valor(Map<String, Object> ponto) {
        return ((Number) ponto.get("valor")).doubleValue();
    }

    @Nested
    @SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:teste-historico;MODE=PostgreSQL",
        "kairos.dados-exemplo=true",
        "kairos.usuario-inicial.email=ana@kairos.local",
        "kairos.usuario-inicial.senha=senha-de-teste",
    })
    @AutoConfigureMockMvc
    class HistoricoDeDemonstracao {
        @Autowired MockMvc mvc;

        @Test
        void vinteESeteMesesDeExemploMaisOMesAtualReal() throws Exception {
            String json = mvc.perform(get("/api/fotografias/mensal").header("Authorization", token(mvc, "ana@kairos.local", "senha-de-teste")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

            List<Map<String, Object>> receita = pontos(json, "carteira", "", "receita_ativa");
            assertEquals(28, receita.size());
            assertEquals(YearMonth.now().toString(), receita.get(27).get("mes"));
            assertEquals(false, receita.get(27).get("exemplo"));                    // o mês atual é real
            assertTrue(receita.subList(0, 27).stream().allMatch(p -> (Boolean) p.get("exemplo")));
            // Cresce ~2% ao mês: 27 meses atrás, ~59% do valor de hoje (1,02^-27), com ruído e sazonalidade.
            double razao = valor(receita.get(0)) / valor(receita.get(27));
            assertTrue(razao > 0.45 && razao < 0.72, "razão " + razao);

            // Um segmento com receita caiu nos últimos 4 meses: há 5 meses era bem maior que hoje.
            // Nos dados de exemplo, é Comércio (segundo em receita; Indústria é o primeiro).
            List<Map<String, Object>> comercio = pontos(json, "segmento", "Comércio", "receita_ativa");
            assertTrue(valor(comercio.get(27)) > 0);
            assertTrue(valor(comercio.get(22)) > valor(comercio.get(27)) * 1.1, "Comércio deveria estar em queda");
            List<Map<String, Object>> industria = pontos(json, "segmento", "Indústria", "receita_ativa");
            assertTrue(valor(industria.get(22)) < valor(industria.get(27)), "Indústria deveria estar crescendo");
        }
    }

    @Nested
    @SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:teste-fotografia;MODE=PostgreSQL",
        "kairos.dados-exemplo=false",
        "kairos.usuario-inicial.email=ana@kairos.local",
        "kairos.usuario-inicial.senha=senha-de-teste",
    })
    @AutoConfigureMockMvc
    class FotografiaDoDia {
        @Autowired MockMvc mvc;
        @Autowired FotografiaService fotografiaService;
        @Autowired FotografiaRepository fotografiaRepository;

        @Test
        void regravacoesAoMesmoTempoNaoSeAtropelam() throws Exception {
            // 8 threads regravando a fotografia de hoje ao mesmo tempo (ex.: alteração na tela + análise automática).
            List<Thread> threads = new java.util.ArrayList<>();
            List<Throwable> erros = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
            for (int i = 0; i < 8; i++) {
                Thread t = new Thread(() -> {
                    try { fotografiaService.registrarHoje(); } catch (Throwable e) { erros.add(e); }
                });
                threads.add(t);
                t.start();
            }
            for (Thread t : threads) t.join();
            assertTrue(erros.isEmpty(), "erros: " + erros);
            long deHoje = fotografiaRepository.findAll().stream().filter(f -> f.getData().equals(java.time.LocalDate.now())).count();
            assertEquals(fotografiaService.calcular(java.time.LocalDate.now()).size(), deHoje); // um jogo só, sem duplicar
        }

        @Test
        void acompanhaAsAlteracoesEGuardaUmPontoPorMes() throws Exception {
            String auth = token(mvc, "ana@kairos.local", "senha-de-teste");
            mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"nomeArquivo": "x.csv", "clientes": [
                          {"codigo": "1", "nome": "X", "consultor": "Ana", "segmento": "Indústria", "nivel": "A"},
                          {"codigo": "2", "nome": "Y", "consultor": "Ana", "segmento": "Comércio", "nivel": "C"}
                        ]}"""))
                .andExpect(status().isOk());
            String resumo = mvc.perform(get("/api/clientes/resumo").header("Authorization", auth)).andReturn().getResponse().getContentAsString();
            int clienteId = JsonPath.<List<Integer>>read(resumo, "$[?(@.codigo == '1')].id").get(0);
            String contrato = mvc.perform(post("/api/clientes/" + clienteId + "/contratos").header("Authorization", auth)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"valor\": 1000, \"status\": 1}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

            String json = mvc.perform(get("/api/fotografias/mensal").header("Authorization", auth)).andReturn().getResponse().getContentAsString();
            assertEquals(1000.0, valor(pontos(json, "carteira", "", "receita_ativa").get(0)));
            assertEquals(2.0, valor(pontos(json, "carteira", "", "clientes").get(0)));
            assertEquals(1.0, valor(pontos(json, "carteira", "", "clientes_ativos").get(0)));
            assertEquals(1.0, valor(pontos(json, "carteira", "", "novos_contratos").get(0)));
            assertEquals(1000.0, valor(pontos(json, "segmento", "Indústria", "receita_ativa").get(0)));
            assertEquals(0.0, valor(pontos(json, "nivel", "C", "receita_ativa").get(0)));

            // Encerrar o contrato: a fotografia de hoje é substituída (continua um ponto só no mês).
            int contratoId = JsonPath.read(contrato, "$.id");
            mvc.perform(patch("/api/contratos/" + contratoId + "/status").header("Authorization", auth)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"status\": 2}"))
                .andExpect(status().isOk());
            json = mvc.perform(get("/api/fotografias/mensal").header("Authorization", auth)).andReturn().getResponse().getContentAsString();
            List<Map<String, Object>> receita = pontos(json, "carteira", "", "receita_ativa");
            assertEquals(1, receita.size());
            assertEquals(0.0, valor(receita.get(0)));
            assertEquals(1.0, valor(pontos(json, "carteira", "", "contratos_encerrados").get(0)));
        }

        @Test
        void previsoesSaoSubstituidasACadaLote() throws Exception {
            String auth = token(mvc, "ana@kairos.local", "senha-de-teste");
            String uma = """
                {"recorte": "carteira", "chave": "", "metrica": "receita_ativa", "metodo": "linear", "principal": true,
                 "erro": 4.2, "mes": "2027-01", "valor": 1000, "inferior": 900, "superior": 1100}""";
            mvc.perform(post("/api/previsoes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                    .content("[" + uma + "," + uma.replace("2027-01", "2027-02") + "]"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.gravadas").value(2));
            mvc.perform(post("/api/previsoes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                    .content("[" + uma + "]"))
                .andExpect(status().isOk());
            mvc.perform(get("/api/previsoes").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].mes").value("2027-01"))
                .andExpect(jsonPath("$[0].principal").value(true));
            // Mês inválido: 400, e as previsões anteriores continuam (rollback).
            mvc.perform(post("/api/previsoes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                    .content("[" + uma.replace("2027-01", "janeiro") + "]"))
                .andExpect(status().isBadRequest());
            mvc.perform(get("/api/previsoes").header("Authorization", auth)).andExpect(jsonPath("$.length()").value(1));
        }
    }
}
