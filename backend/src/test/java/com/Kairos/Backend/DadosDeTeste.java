package com.Kairos.Backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;

import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

// Monta dados nas tabelas para os testes de leitura.
//
// Em produção, quem grava clientes, contratos e o resto é o serviço Python; o backend não tem nem como
// gravar (os repositórios são só de leitura). Nos testes o Python não sobe, então os dados entram
// direto por SQL (JdbcTemplate), como se o Python tivesse gravado.
class DadosDeTeste {

    private final JdbcTemplate jdbc;

    DadosDeTeste(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Apaga tudo menos os usuários (o usuário inicial é criado uma vez, quando o backend sobe).
    void limpar() {
        for (String tabela : new String[] {"envio_clientes", "insights", "atendimentos", "servico", "contrato", "telemetria", "fotografias",
                                           "previsoes", "precos_servicos", "necessidades", "clientes"}) {
            jdbc.update("DELETE FROM " + tabela);
        }
        jdbc.update("UPDATE usuarios SET consultor_id = NULL");
        jdbc.update("DELETE FROM consultor");
    }

    int consultor(String nome) {
        return inserir("INSERT INTO consultor (nome, area) VALUES (?, 0)", nome);
    }

    int cliente(String codigo, String nome, int consultor, String segmento, String nivel, Double faturamento,
                String faixa, Double faixaOrdem) {
        return inserir("INSERT INTO clientes (codigo, nome, consultor_id, segmento, nivel, faturamento, faixa_faturamento,"
            + " faixa_ordem, data_cadastro) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
            codigo, nome, consultor, segmento, nivel, faturamento, faixa, faixaOrdem, LocalDate.now());
    }

    int contrato(int cliente, double valor, int status) {
        return inserir("INSERT INTO contrato (cliente_id, valor, status, data_inicio) VALUES (?, ?, ?, ?)",
            cliente, valor, status, LocalDate.now());
    }

    // Serviço da planilha (sem contrato).
    void servico(int cliente, String nome) {
        inserir("INSERT INTO servico (cliente_id, categoria, nome, descricao) VALUES (?, ?, ?, '')", cliente, nome, nome);
    }

    void necessidade(String nome, String segmento, String porte, String importancia, String atendidaPor) {
        inserir("INSERT INTO necessidades (nome, segmento, porte_minimo, importancia, atendida_por, motivo, pergunta,"
            + " referencia_inicial) VALUES (?, ?, ?, ?, ?, 'Motivo.', 'Pergunta?', TRUE)",
            nome, segmento, porte, importancia, atendidaPor);
    }

    int atendimento(int cliente, String resumo, String proximoPasso, LocalDate retornoEm, boolean feito) {
        return inserir("INSERT INTO atendimentos (cliente_id, data, autor, resumo, proximo_passo, retorno_em, retorno_feito)"
            + " VALUES (?, ?, 'Ana Teste', ?, ?, ?, ?)", cliente, LocalDate.now(), resumo, proximoPasso, retornoEm, feito);
    }

    void fotografia(LocalDate data, String recorte, String chave, String metrica, double valor, boolean exemplo) {
        inserir("INSERT INTO fotografias (data, recorte, chave, metrica, valor, exemplo) VALUES (?, ?, ?, ?, ?, ?)",
            data, recorte, chave, metrica, valor, exemplo);
    }

    int envio(int consultor, String arquivo, int registros) {
        return inserir("INSERT INTO telemetria (consultor_id, nome_arquivo, registros_processados, status, data_upload)"
            + " VALUES (?, ?, ?, 'PROCESSADO', CURRENT_TIMESTAMP)", consultor, arquivo, registros);
    }

    // O cliente veio nesse envio de planilha (tabela envio_clientes, chave composta: sem id gerado).
    void vinculo(int envio, int cliente) {
        jdbc.update("INSERT INTO envio_clientes (telemetria_id, cliente_id) VALUES (?, ?)", envio, cliente);
    }

    // INSERT que devolve o id gerado pelo banco.
    private int inserir(String sql, Object... valores) {
        GeneratedKeyHolder chave = new GeneratedKeyHolder();
        jdbc.update(conexao -> {
            PreparedStatement comando = conexao.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < valores.length; i++) {
                comando.setObject(i + 1, valores[i]);
            }
            return comando;
        }, chave);
        return ((Number) chave.getKeys().get("id")).intValue();
    }

    // "Bearer <token>" de um login de verdade (POST /api/auth/login).
    static String token(MockMvc mvc, String email, String senha) throws Exception {
        String resposta = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}"))
            .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(resposta, "$.token");
    }
}
