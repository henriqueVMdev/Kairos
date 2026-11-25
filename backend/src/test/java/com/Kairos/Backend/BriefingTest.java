package com.Kairos.Backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

// Briefing do atendimento e registro de atendimentos.
// Clínica de porte médio (faixa 4,8 a 30 milhões) que só tem internet e telefonia, com 3 pares que têm
// firewall e link dedicado. Pela referência inicial, faltam 2 essenciais: link de alta disponibilidade e LGPD.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:teste-briefing;MODE=PostgreSQL",
    "kairos.dados-exemplo=false",
    "kairos.usuario-inicial.email=ana@kairos.local",
    "kairos.usuario-inicial.senha=senha-de-teste",
    "kairos.usuario-inicial.nome=Ana Teste",
})
@AutoConfigureMockMvc
class BriefingTest {

    @Autowired MockMvc mvc;

    @Test
    void perfilNecessidadesRoteiroEAtendimentos() throws Exception {
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@kairos.local\",\"senha\":\"senha-de-teste\"}")).andReturn().getResponse().getContentAsString();
        String auth = "Bearer " + JsonPath.read(login, "$.token");

        String linha = "{\"codigo\": \"%s\", \"nome\": \"%s\", \"consultor\": \"Ana Teste\", \"segmento\": \"Serviços\", \"nivel\": \"B\", "
            + "\"faixaFaturamento\": \"4,8 a 30 milhões\", \"servicos\": %s}";
        String lote = "{\"nomeArquivo\": \"x.csv\", \"clientes\": [" + String.join(",",
            linha.formatted("1", "Clínica Alvo", "[\"Internet banda larga\", \"Telefonia IP\"]"),
            linha.formatted("2", "Par 1", "[\"Firewall gerenciado\", \"Link dedicado\"]"),
            linha.formatted("3", "Par 2", "[\"Firewall gerenciado\", \"Link dedicado\"]"),
            linha.formatted("4", "Par 3", "[\"Firewall gerenciado\"]")) + "]}";
        mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(lote))
            .andExpect(status().isOk());
        String resumo = mvc.perform(get("/api/clientes/resumo").header("Authorization", auth)).andReturn().getResponse().getContentAsString();
        int id = JsonPath.<List<Integer>>read(resumo, "$[?(@.codigo == '1')].id").get(0);

        mvc.perform(get("/api/clientes/" + id + "/briefing").header("Authorization", auth))
            .andExpect(status().isOk())
            // Perfil: faixa de 4,8 a 30 milhões (referência 17,4 mi) = média empresa (BNDES).
            .andExpect(jsonPath("$.perfil.porte").value("media"))
            .andExpect(jsonPath("$.perfil.porteNome").value("Média empresa"))
            .andExpect(jsonPath("$.perfil.faturamentoEstimado").value(true))
            .andExpect(jsonPath("$.perfil.resumo").value(org.hamcrest.Matchers.startsWith("Média empresa de serviços, faturando por volta de R$ 1,5 milhão por mês")))
            // Necessidades: 3 essenciais (conectividade, link de alta disponibilidade, LGPD), 2 faltando.
            .andExpect(jsonPath("$.essenciais").value(3))
            .andExpect(jsonPath("$.essenciaisFaltando").value(2))
            // A de LGPD (do segmento) ganha das de firewall gerais: firewall aparece uma vez só.
            .andExpect(jsonPath("$.necessidades[?(@.atendidaPor[0] == 'Firewall gerenciado')].nome")
                .value(org.hamcrest.Matchers.contains("Proteção de dados pessoais (LGPD)")))
            .andExpect(jsonPath("$.necessidades[?(@.nome == 'Conectividade principal')].servicoDoCliente")
                .value(org.hamcrest.Matchers.contains("Internet banda larga")))
            .andExpect(jsonPath("$.necessidades[?(@.nome == 'Proteção de dados pessoais (LGPD)')].paresComServico")
                .value(org.hamcrest.Matchers.contains(3)))
            // Roteiro: os 2 riscos essenciais e a recomendação que falta (backup em nuvem).
            .andExpect(jsonPath("$.roteiro[*].tipo").value(org.hamcrest.Matchers.contains("risco", "risco", "sugerir")))
            .andExpect(jsonPath("$.roteiro[0].titulo").value("Link de alta disponibilidade"))
            .andExpect(jsonPath("$.roteiro[1].titulo").value("Proteção de dados pessoais (LGPD)"));

        // Atendimento com próximo passo e retorno para ontem: entra no roteiro e aparece atrasado nos retornos.
        String ontem = LocalDate.now().minusDays(1).toString();
        String criado = mvc.perform(post("/api/clientes/" + id + "/atendimentos").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"resumo\": \"Conversamos sobre a rede da clínica.\", \"proximoPasso\": \"Enviar proposta de firewall\", \"retornoEm\": \"" + ontem + "\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.autor").value("Ana Teste"))
            .andReturn().getResponse().getContentAsString();
        int atendimento = JsonPath.read(criado, "$.id");
        mvc.perform(get("/api/clientes/" + id + "/briefing").header("Authorization", auth))
            .andExpect(jsonPath("$.roteiro[0].tipo").value("retomar"))
            .andExpect(jsonPath("$.roteiro[0].fala").value("Enviar proposta de firewall"));
        mvc.perform(get("/api/atendimentos/retornos").header("Authorization", auth))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].atrasado").value(true))
            .andExpect(jsonPath("$[0].clienteNome").value("Clínica Alvo"));
        // Resumo vazio = 400.
        mvc.perform(post("/api/clientes/" + id + "/atendimentos").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"resumo\": \"  \"}"))
            .andExpect(status().isBadRequest());

        // Retorno feito: sai da lista e do roteiro.
        mvc.perform(patch("/api/atendimentos/" + atendimento + "/retorno").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"feito\": true}"))
            .andExpect(status().isOk());
        mvc.perform(get("/api/atendimentos/retornos").header("Authorization", auth)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/clientes/" + id + "/briefing").header("Authorization", auth))
            .andExpect(jsonPath("$.roteiro[0].tipo").value("risco"));

        // Editar uma necessidade da referência: deixa de ser "referência inicial".
        String base = mvc.perform(get("/api/necessidades").header("Authorization", auth)).andReturn().getResponse().getContentAsString();
        int necessidade = JsonPath.<List<Integer>>read(base, "$[?(@.nome == 'Backup em nuvem')].id").get(0);
        mvc.perform(put("/api/necessidades/" + necessidade).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"Backup em nuvem\", \"segmento\": \"Serviços\", \"porteMinimo\": \"medio\", \"importancia\": \"essencial\","
                    + " \"atendidaPor\": \"Data center\", \"motivo\": \"Dados perdidos não voltam.\", \"pergunta\": \"Onde fica a cópia?\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.referenciaInicial").value(false));
        // Agora é essencial: são 3 faltando.
        mvc.perform(get("/api/clientes/" + id + "/briefing").header("Authorization", auth))
            .andExpect(jsonPath("$.essenciaisFaltando").value(3));

        // Excluir o cliente leva os atendimentos junto (sem erro de chave estrangeira).
        mvc.perform(delete("/api/clientes/" + id).header("Authorization", auth)).andExpect(status().isNoContent());
    }
}
