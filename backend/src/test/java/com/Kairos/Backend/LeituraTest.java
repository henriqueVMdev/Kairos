package com.Kairos.Backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.Kairos.Backend.service.PythonCliente;
import com.jayway.jsonpath.JsonPath;

// As telas que o backend monta LENDO o banco: briefing, análise do cliente, séries e resumo dos consultores.
// Os dados entram por SQL (DadosDeTeste), como se o Python tivesse gravado.
@SpringBootTest
@AutoConfigureMockMvc
class LeituraTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean PythonCliente python;

    DadosDeTeste dados;
    String auth;

    @BeforeEach
    void preparar() throws Exception {
        dados = new DadosDeTeste(jdbc);
        dados.limpar();
        auth = DadosDeTeste.token(mvc, "teste@kairos.local", "senha-de-teste");
    }

    @AfterEach
    void apagar() {
        dados.limpar();
    }

    // Painel "só desta planilha": só os clientes (e contratos) que vieram naquele envio; o geral continua com todos.
    @Test
    void painelDoEnvioTemSoOsClientesDaqueleEnvio() throws Exception {
        int ana = dados.consultor("Ana Teste");
        int a = dados.cliente("1", "Cliente A", ana, "Indústria", "A", 100.0, null, null);
        int b = dados.cliente("2", "Cliente B", ana, "Comércio", "B", 50.0, null, null);
        dados.cliente("3", "Cliente C (cadastrado à mão)", ana, "Serviços", "C", 10.0, null, null);
        dados.contrato(a, 1000, 1);
        dados.contrato(b, 500, 1);
        int envio1 = dados.envio(ana, "janeiro.xlsx", 2);
        int envio2 = dados.envio(ana, "fevereiro.xlsx", 1);
        dados.vinculo(envio1, a);
        dados.vinculo(envio1, b);
        dados.vinculo(envio2, b);   // B veio nas duas planilhas

        mvc.perform(get("/api/painel/envio/" + envio1).header("Authorization", auth))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.clientes.total").value(2))
            .andExpect(jsonPath("$.contratos.total").value(2))
            .andExpect(jsonPath("$.envios.length()").value(1))
            .andExpect(jsonPath("$.envios[0].nomeArquivo").value("janeiro.xlsx"))
            .andExpect(jsonPath("$.envios[0].clientes").value(2));
        mvc.perform(get("/api/painel/envio/" + envio2).header("Authorization", auth))
            .andExpect(jsonPath("$.clientes.total").value(1))
            .andExpect(jsonPath("$.contratos.total").value(1));
        // O geral tem os 3 (inclusive o cadastrado à mão) e a lista de envios diz quantos clientes cada um trouxe.
        mvc.perform(get("/api/painel").header("Authorization", auth))
            .andExpect(jsonPath("$.clientes.total").value(3))
            .andExpect(jsonPath("$.envios[0].clientes").value(1))
            .andExpect(jsonPath("$.envios[1].clientes").value(2));
        mvc.perform(get("/api/telemetria").header("Authorization", auth))
            .andExpect(jsonPath("$[1].clientes").value(2));
        // Envio que não existe: 404.
        mvc.perform(get("/api/painel/envio/99999").header("Authorization", auth)).andExpect(status().isNotFound());
    }

    // Clínica de porte médio (faixa 4,8 a 30 milhões) que só tem internet e telefonia, com 3 pares que têm
    // firewall e link dedicado. Pela referência, faltam 2 essenciais: link de alta disponibilidade e LGPD.
    @Test
    void briefingComPerfilNecessidadesRoteiroERetornos() throws Exception {
        int ana = dados.consultor("Ana Teste");
        String faixa = "4,8 a 30 milhões";
        int alvo = dados.cliente("1", "Clínica Alvo", ana, "Serviços", "B", null, faixa, 17_400_000.0);
        dados.servico(alvo, "Internet banda larga");
        dados.servico(alvo, "Telefonia IP");
        for (int i = 1; i <= 3; i++) {
            int par = dados.cliente(String.valueOf(i + 1), "Par " + i, ana, "Serviços", "B", null, faixa, 17_400_000.0);
            dados.servico(par, "Firewall gerenciado");
            if (i < 3) dados.servico(par, "Link dedicado");
        }
        dados.necessidade("Conectividade principal", "*", "pequeno", "essencial", "Link dedicado; Internet banda larga");
        dados.necessidade("Link de alta disponibilidade", "*", "medio", "essencial", "Link dedicado");
        dados.necessidade("Segurança da rede", "*", "pequeno", "recomendado", "Firewall gerenciado");
        dados.necessidade("Segurança da rede (porte médio)", "*", "medio", "essencial", "Firewall gerenciado");
        dados.necessidade("Comunicação de voz", "*", "pequeno", "recomendado", "Telefonia IP");
        dados.necessidade("Proteção de dados pessoais (LGPD)", "Serviços", "pequeno", "essencial", "Firewall gerenciado");
        dados.necessidade("Backup em nuvem", "Serviços", "medio", "recomendado", "Data center");

        mvc.perform(get("/api/clientes/" + alvo + "/briefing").header("Authorization", auth))
            .andExpect(status().isOk())
            // Perfil: faixa de 4,8 a 30 milhões (referência 17,4 mi) = média empresa (BNDES).
            .andExpect(jsonPath("$.perfil.porte").value("media"))
            .andExpect(jsonPath("$.perfil.porteNome").value("Média empresa"))
            .andExpect(jsonPath("$.perfil.faturamentoEstimado").value(true))
            .andExpect(jsonPath("$.perfil.resumo").value(Matchers.startsWith("Média empresa de serviços, faturando por volta de R$ 1,5 milhão por mês")))
            // 3 essenciais (conectividade, link de alta disponibilidade, LGPD), 2 faltando.
            .andExpect(jsonPath("$.essenciais").value(3))
            .andExpect(jsonPath("$.essenciaisFaltando").value(2))
            // A de LGPD (do segmento) ganha das de firewall gerais: firewall aparece uma vez só.
            .andExpect(jsonPath("$.necessidades[?(@.atendidaPor[0] == 'Firewall gerenciado')].nome")
                .value(Matchers.contains("Proteção de dados pessoais (LGPD)")))
            .andExpect(jsonPath("$.necessidades[?(@.nome == 'Conectividade principal')].servicoDoCliente")
                .value(Matchers.contains("Internet banda larga")))
            .andExpect(jsonPath("$.necessidades[?(@.nome == 'Proteção de dados pessoais (LGPD)')].paresComServico")
                .value(Matchers.contains(3)))
            // Roteiro: os 2 riscos essenciais e a recomendação que falta (backup em nuvem).
            .andExpect(jsonPath("$.roteiro[*].tipo").value(Matchers.contains("risco", "risco", "sugerir")))
            .andExpect(jsonPath("$.roteiro[0].titulo").value("Link de alta disponibilidade"))
            .andExpect(jsonPath("$.roteiro[1].titulo").value("Proteção de dados pessoais (LGPD)"));

        // Atendimento com próximo passo e retorno para ontem: entra no roteiro e aparece atrasado nos retornos.
        int atendimento = dados.atendimento(alvo, "Conversamos sobre a rede.", "Enviar proposta de firewall",
            LocalDate.now().minusDays(1), false);
        mvc.perform(get("/api/clientes/" + alvo + "/briefing").header("Authorization", auth))
            .andExpect(jsonPath("$.roteiro[0].tipo").value("retomar"))
            .andExpect(jsonPath("$.roteiro[0].fala").value("Enviar proposta de firewall"));
        mvc.perform(get("/api/atendimentos/retornos").header("Authorization", auth))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].atrasado").value(true))
            .andExpect(jsonPath("$[0].clienteNome").value("Clínica Alvo"));

        // Retorno feito (o Python marca): sai da lista e do roteiro.
        jdbc.update("UPDATE atendimentos SET retorno_feito = TRUE WHERE id = ?", atendimento);
        mvc.perform(get("/api/atendimentos/retornos").header("Authorization", auth)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/clientes/" + alvo + "/briefing").header("Authorization", auth))
            .andExpect(jsonPath("$.roteiro[0].tipo").value("risco"));
        mvc.perform(get("/api/clientes/99999/briefing").header("Authorization", auth)).andExpect(status().isNotFound());
    }

    // 4 clientes de Indústria nível B, faturamento 1,2 mi, pagando 1.000, 2.000, 3.000 e 500 (o alvo).
    @Test
    void analiseComparaComOsParesEMostraOPotencial() throws Exception {
        int ana = dados.consultor("Ana Teste");
        int[] receitas = {1000, 2000, 3000, 500};
        String[][] servicos = {{"Firewall", "Link"}, {"Firewall", "Link"}, {"Firewall"}, {"Link"}};
        int alvo = 0;
        for (int i = 0; i < 4; i++) {
            alvo = dados.cliente(String.valueOf(i + 1), "P" + i, ana, "Indústria", "B", 1_200_000.0, null, null);
            dados.contrato(alvo, receitas[i], 1);
            for (String s : servicos[i]) dados.servico(alvo, s);
            dados.fotografia(LocalDate.now(), "cliente", String.valueOf(alvo), "receita_ativa", receitas[i], false);
        }

        mvc.perform(get("/api/clientes/" + alvo + "/analise").header("Authorization", auth))
            .andExpect(status().isOk())
            // 500 de 6.500 na carteira; 500 × 12 / 1.200.000 = 0,5% do faturamento; pares na mediana: 2.000 -> 2%.
            .andExpect(jsonPath("$.resumo.receitaMensal").value(500.0))
            .andExpect(jsonPath("$.resumo.participacaoCarteira").value(Matchers.closeTo(500.0 / 6500, 1e-9), Double.class))
            .andExpect(jsonPath("$.resumo.participacaoFaturamento").value(Matchers.closeTo(0.005, 1e-9), Double.class))
            .andExpect(jsonPath("$.resumo.participacaoPares").value(Matchers.closeTo(0.02, 1e-9), Double.class))
            // Potencial: pagar como a mediana dos pares (2% de 1,2 mi por ano = 2.000/mês) -> +1.500 por mês.
            .andExpect(jsonPath("$.resumo.potencialMensal").value(Matchers.closeTo(1500.0, 1e-6), Double.class))
            .andExpect(jsonPath("$.resumo.posicaoSegmento").value(4))
            .andExpect(jsonPath("$.pares.criterio").value("Indústria · nível B"))
            .andExpect(jsonPath("$.pares.quantidade").value(3))
            .andExpect(jsonPath("$.pares.metricas[0].mediana").value(2000.0))
            .andExpect(jsonPath("$.pares.metricas[0].minimo").value(500.0))
            .andExpect(jsonPath("$.pares.metricas[0].maximo").value(3000.0))
            // Mapa de serviços: Firewall (3 de 3 pares, ele não tem) vem antes de Link (2 de 3, ele tem).
            .andExpect(jsonPath("$.servicos[0].nome").value("Firewall"))
            .andExpect(jsonPath("$.servicos[0].paresComServico").value(3))
            .andExpect(jsonPath("$.servicos[0].clienteTem").value(false))
            .andExpect(jsonPath("$.servicos[1].clienteTem").value(true))
            // Evolução: a fotografia de hoje tem a receita dele e a mediana dos pares.
            .andExpect(jsonPath("$.evolucao[0].receita").value(500.0))
            .andExpect(jsonPath("$.evolucao[0].medianaPares").value(2000.0));

        mvc.perform(get("/api/clientes/99999/analise").header("Authorization", auth)).andExpect(status().isNotFound());
    }

    @Test
    void seriesTemUmPontoPorMesEORealGanhaDoExemplo() throws Exception {
        LocalDate hoje = LocalDate.now();
        YearMonth atual = YearMonth.from(hoje);
        dados.fotografia(atual.minusMonths(2).atEndOfMonth(), "carteira", "", "receita_ativa", 800, true);
        // Real no dia 1º e exemplo no último dia: a real vence mesmo com data menor. Antes a real era "hoje" e o
        // exemplo o dia 1º, e o teste quebrava todo dia 1º (as duas na mesma data violam a chave única).
        dados.fotografia(atual.atDay(1), "carteira", "", "receita_ativa", 1000, false);
        dados.fotografia(atual.atEndOfMonth(), "carteira", "", "receita_ativa", 900, true);
        dados.fotografia(hoje, "cliente", "1", "receita_ativa", 50, false);            // por cliente fica de fora

        String json = mvc.perform(get("/api/fotografias/mensal").header("Authorization", auth))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(1, JsonPath.<List<Object>>read(json, "$").size());
        List<Map<String, Object>> pontos = JsonPath.read(json, "$[0].pontos");
        assertEquals(2, pontos.size());
        assertEquals(atual.minusMonths(2).toString(), pontos.get(0).get("mes"));
        assertEquals(1000.0, ((Number) pontos.get(1).get("valor")).doubleValue());
        assertEquals(false, pontos.get(1).get("exemplo"));
    }

    @Test
    void resumoDosConsultoresJuntaCarteiraEnviosELogin() throws Exception {
        int ana = dados.consultor("Ana Teste");
        int bruno = dados.consultor("Bruno Teste");
        jdbc.update("UPDATE usuarios SET consultor_id = ? WHERE email = 'teste@kairos.local'", ana);
        dados.cliente("1", "X", bruno, "Indústria", "A", null, null, null);
        dados.cliente("2", "Y", bruno, "Comércio", "C", null, null, null);
        dados.envio(ana, "carteira.xlsx", 2);

        mvc.perform(get("/api/consultores/resumo").header("Authorization", auth))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].nome").value("Ana Teste"))
            .andExpect(jsonPath("$[0].login").value("teste@kairos.local"))
            .andExpect(jsonPath("$[0].envios").value(1))
            .andExpect(jsonPath("$[1].nome").value("Bruno Teste"))
            .andExpect(jsonPath("$[1].clientes").value(2))
            .andExpect(jsonPath("$[1].porNivel.A").value(1))
            .andExpect(jsonPath("$[1].porNivel.C").value(1))
            .andExpect(jsonPath("$[1].login").doesNotExist());
        mvc.perform(get("/api/telemetria").header("Authorization", auth))
            .andExpect(jsonPath("$[0].nomeArquivo").value("carteira.xlsx"))
            .andExpect(jsonPath("$[0].consultor").value("Ana Teste"));
    }
}
