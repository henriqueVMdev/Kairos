package com.Kairos.Backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.LoteClientesDTO;
import com.Kairos.Backend.service.PythonCliente;

// Regra de ouro na prática: o backend confere login, perfil e formato (Bean Validation) e REPASSA ao Python.
// O Python aqui é um dublê (@MockitoBean): o teste confere o que o backend mandou para ele e como o backend
// reage às respostas dele (sucesso, conflito, fora do ar).
@SpringBootTest
@AutoConfigureMockMvc
class RepasseAoPythonTest {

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

    static final String LOTE_VALIDO = """
        {"nomeArquivo": "carteira.xlsx", "clientes": [
          {"codigo": "1", "consultor": "Bruno", "segmento": "Indústria", "nivel": "a", "servicos": ["Link dedicado"]},
          {"codigo": "2", "consultor": "Bruno", "segmento": "Comércio", "nivel": "C", "email": "Y@EMPRESA.COM"}
        ]}""";

    @Test
    void loteValidoVaiParaOPythonComOConsultorDeQuemEnviou() throws Exception {
        // O usuário logado é ligado ao consultor "Ana Teste": é ela que aparece como quem enviou.
        int ana = dados.consultor("Ana Teste");
        jdbc.update("UPDATE usuarios SET consultor_id = ? WHERE email = 'teste@kairos.local'", ana);
        when(python.post(eq("/clientes/lote"), any(), eq(LoteClientesDTO.Resultado.class)))
            .thenReturn(new LoteClientesDTO.Resultado(2, 0, List.of()));

        mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(LOTE_VALIDO))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.criados").value(2));

        ArgumentCaptor<Object> enviado = ArgumentCaptor.forClass(Object.class);
        verify(python).post(eq("/clientes/lote"), enviado.capture(), eq(LoteClientesDTO.Resultado.class));
        LoteClientesDTO.ParaPython lote = (LoteClientesDTO.ParaPython) enviado.getValue();
        assertEquals(ana, lote.consultorId());          // descoberto pelo login, nunca pelo front
        assertEquals("carteira.xlsx", lote.nomeArquivo());
        assertEquals(2, lote.clientes().size());
    }

    @Test
    void loteInvalidoPara400SemChamarOPython() throws Exception {
        mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"clientes": [{"codigo": " ", "consultor": "Ana", "segmento": "Indústria", "nivel": "D", "email": "sem-dominio"}]}"""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campos['clientes[0].codigo']").value("informe o código do cliente"))
            .andExpect(jsonPath("$.campos['clientes[0].nivel']").value("use A, B ou C"))
            .andExpect(jsonPath("$.campos['clientes[0].email']").value("e-mail inválido"));
        mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"clientes\": []}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campos.clientes").value("a planilha enviada não tem clientes"));
        mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{ isto não é json"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(python);
    }

    @Test
    void respostaDoPythonChegaAoFrontComOMesmoCodigo() throws Exception {
        // Conflito de regra de negócio (e-mail de outro cliente): o 409 e a mensagem do Python passam direto.
        when(python.post(eq("/clientes/lote"), any(), eq(LoteClientesDTO.Resultado.class)))
            .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Cliente 2: o e-mail y@empresa.com já é do cliente 9."));
        mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(LOTE_VALIDO))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.mensagem").value("Cliente 2: o e-mail y@empresa.com já é do cliente 9."));

        // Python fora do ar: 503 com mensagem que o consultor entende.
        when(python.post(eq("/clientes/lote"), any(), eq(LoteClientesDTO.Resultado.class)))
            .thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "O serviço de dados (Python) não está respondendo."));
        mvc.perform(post("/api/clientes/lote").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(LOTE_VALIDO))
            .andExpect(status().isServiceUnavailable());
    }

    @Test
    void edicaoEExclusaoConferemOClienteAntesDeRepassar() throws Exception {
        // Cliente que não existe: 404 aqui mesmo, sem incomodar o Python.
        mvc.perform(put("/api/clientes/999").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"X\", \"segmento\": \"Indústria\"}"))
            .andExpect(status().isNotFound());
        verifyNoInteractions(python);

        int ana = dados.consultor("Ana Teste");
        int id = dados.cliente("10", "Cliente Dez", ana, "Indústria", "B", null, null, null);
        // Nome vazio e nível fora de A/B/C: 400 pela Bean Validation.
        mvc.perform(put("/api/clientes/" + id).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"\", \"segmento\": \"Indústria\", \"nivel\": \"Z\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campos.nome").exists())
            .andExpect(jsonPath("$.campos.nivel").value("use A, B ou C"));
        mvc.perform(put("/api/clientes/" + id).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"Cliente Dez Ltda\", \"segmento\": \"Indústria\", \"nivel\": \"A\"}"))
            .andExpect(status().isNoContent());
        verify(python).put(eq("/clientes/" + id), any());
        mvc.perform(delete("/api/clientes/" + id).header("Authorization", auth)).andExpect(status().isNoContent());
        verify(python).delete("/clientes/" + id);
    }

    @Test
    void novoClienteVaiParaOPythonComOConsultorEscolhidoOuODoLogin() throws Exception {
        int ana = dados.consultor("Ana Teste");
        int bruno = dados.consultor("Bruno Teste");
        jdbc.update("UPDATE usuarios SET consultor_id = ? WHERE email = 'teste@kairos.local'", ana);
        when(python.post(eq("/clientes"), any(), eq(PythonCliente.Criado.class))).thenReturn(new PythonCliente.Criado(77));

        // Sem consultor no formulário: vale o de quem está logado (Ana).
        mvc.perform(post("/api/clientes").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"Padaria do Zé\", \"segmento\": \"Comércio\", \"nivel\": \"b\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(77));
        // Com consultor escolhido: vale o escolhido (Bruno), não o do login.
        mvc.perform(post("/api/clientes").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"Oficina Dois\", \"segmento\": \"Serviços\", \"consultorId\": " + bruno + "}"))
            .andExpect(status().isCreated());

        ArgumentCaptor<Object> enviado = ArgumentCaptor.forClass(Object.class);
        verify(python, org.mockito.Mockito.times(2)).post(eq("/clientes"), enviado.capture(), eq(PythonCliente.Criado.class));
        var primeiro = (com.Kairos.Backend.dto.FormulariosDTO.NovoCliente) enviado.getAllValues().get(0);
        var segundo = (com.Kairos.Backend.dto.FormulariosDTO.NovoCliente) enviado.getAllValues().get(1);
        assertEquals(ana, primeiro.consultorId());
        assertEquals("Padaria do Zé", primeiro.nome());
        assertEquals(bruno, segundo.consultorId());
    }

    @Test
    void novoClienteInvalidoOuComConsultorInexistenteNaoChegaAoPython() throws Exception {
        mvc.perform(post("/api/clientes").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \" \", \"segmento\": \"\", \"nivel\": \"Z\", \"email\": \"sem-dominio\", \"faturamento\": -1}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campos.nome").value("informe o nome"))
            .andExpect(jsonPath("$.campos.segmento").value("informe o segmento"))
            .andExpect(jsonPath("$.campos.nivel").value("use A, B ou C"))
            .andExpect(jsonPath("$.campos.email").exists())
            .andExpect(jsonPath("$.campos.faturamento").value("não pode ser negativo"));
        mvc.perform(post("/api/clientes").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"X\", \"segmento\": \"Comércio\", \"consultorId\": 99999}"))
            .andExpect(status().isNotFound());
        verifyNoInteractions(python);

        // Código repetido: o 409 do Python chega ao front com a mensagem dele.
        when(python.post(eq("/clientes"), any(), eq(PythonCliente.Criado.class)))
            .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Já existe um cliente com o código 10."));
        mvc.perform(post("/api/clientes").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"X\", \"segmento\": \"Comércio\", \"codigo\": \"10\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.mensagem").value("Já existe um cliente com o código 10."));
    }

    @Test
    void contratoComValorInvalidoNaoChegaAoPython() throws Exception {
        int id = dados.cliente("11", "Cliente Onze", dados.consultor("Ana Teste"), "Comércio", "C", null, null, null);
        mvc.perform(post("/api/clientes/" + id + "/contratos").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"valor\": -5, \"status\": 7}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campos.valor").value("informe um valor maior que zero"))
            .andExpect(jsonPath("$.campos.status").value("use 0, 1 ou 2"));
        verifyNoInteractions(python);
    }

    @Test
    void precoNegativoParaNaValidacaoDaLista() throws Exception {
        mvc.perform(put("/api/precos").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("[{\"nome\": \"Link dedicado\", \"valorMensal\": -1}]"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(python);
    }

    @Test
    void atendimentoLevaOAutorDoLogin() throws Exception {
        int ana = dados.consultor("Ana Teste");
        jdbc.update("UPDATE usuarios SET consultor_id = ? WHERE email = 'teste@kairos.local'", ana);
        int cliente = dados.cliente("12", "Cliente Doze", ana, "Serviços", "A", null, null, null);
        int atendimento = dados.atendimento(cliente, "Conversa", null, null, false);
        when(python.post(eq("/clientes/" + cliente + "/atendimentos"), any(), eq(PythonCliente.Criado.class)))
            .thenReturn(new PythonCliente.Criado(atendimento));

        mvc.perform(post("/api/clientes/" + cliente + "/atendimentos").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"resumo\": \"Conversa\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(atendimento));
        ArgumentCaptor<Object> enviado = ArgumentCaptor.forClass(Object.class);
        verify(python).post(eq("/clientes/" + cliente + "/atendimentos"), enviado.capture(), eq(PythonCliente.Criado.class));
        var paraPython = (com.Kairos.Backend.dto.AtendimentoDTO.ParaPython) enviado.getValue();
        assertEquals("Ana Teste", paraPython.autor());
        assertNull(paraPython.proximoPasso());
    }
}
