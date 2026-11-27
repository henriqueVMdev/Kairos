package com.Kairos.Backend.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

// Cliente HTTP do serviço Python (FastAPI, pasta data-python/). É a "chamada ao Python" do backend.
//
// Regra de ouro do Kairós: o backend só grava a tabela de usuários. Toda gravação de dados da carteira
// (planilha, clientes, contratos, atendimentos, preços...) e toda análise passam por aqui:
//   1. o controller recebe a requisição; o Spring Security já conferiu o token e o perfil;
//   2. o @Valid confere o formato do JSON (Bean Validation);
//   3. este cliente repassa ao Python, com a chave do serviço no cabeçalho X-Chave-Servico;
//   4. o Python limpa, confere de novo e grava; o backend devolve a resposta ao front.
//
// RestClient: o cliente HTTP síncrono do Spring (6.1+). baseUrl + caminho = endereço completo.
@Component
public class PythonCliente {

    private final RestClient http;
    private final ObjectMapper json;

    public PythonCliente(@Value("${kairos.python.url}") String url, @Value("${kairos.python.chave}") String chave,
                         RestClient.Builder construtor, ObjectMapper json) {
        // Tempo para CONECTAR curto (o serviço está ligado ou não está) e para RESPONDER longo:
        // o recálculo ajusta modelos de previsão e pode levar dezenas de segundos.
        // JdkClientHttpRequestFactory usa o HttpClient do próprio Java (11+), que aceita PATCH
        // (o HttpURLConnection antigo, usado pelo SimpleClientHttpRequestFactory, não aceita).
        HttpClient cliente = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)   // o uvicorn fala HTTP/1.1
            .connectTimeout(Duration.ofSeconds(5))
            .build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(cliente);
        fabrica.setReadTimeout(Duration.ofSeconds(180));
        this.http = construtor
            .baseUrl(url)
            .defaultHeader("X-Chave-Servico", chave)
            .requestFactory(fabrica)
            // Resposta de erro do Python (4xx/5xx) vira ResponseStatusException com a mensagem dele.
            .defaultStatusHandler(HttpStatusCode::isError, (requisicao, resposta) -> {
                throw traduzir(resposta.getStatusCode(), new String(resposta.getBody().readAllBytes()));
            })
            .build();
        this.json = json;
    }

    // Um id criado pelo Python: { "id": 42 }
    public record Criado(int id) {}

    public <T> T post(String caminho, Object corpo, Class<T> resposta) {
        return chamar(() -> http.post().uri(caminho).contentType(MediaType.APPLICATION_JSON)
            .body(corpo == null ? "{}" : corpo).retrieve().body(resposta));
    }

    public void put(String caminho, Object corpo) {
        chamar(() -> http.put().uri(caminho).contentType(MediaType.APPLICATION_JSON).body(corpo).retrieve().toBodilessEntity());
    }

    public void patch(String caminho, Object corpo) {
        chamar(() -> http.patch().uri(caminho).contentType(MediaType.APPLICATION_JSON).body(corpo).retrieve().toBodilessEntity());
    }

    public void delete(String caminho) {
        chamar(() -> http.delete().uri(caminho).retrieve().toBodilessEntity());
    }

    public JsonNode get(String caminho) {
        return chamar(() -> http.get().uri(caminho).retrieve().body(JsonNode.class));
    }

    // Python desligado ou fora do ar: 503, com uma mensagem que diz o que fazer.
    private static <T> T chamar(Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (ResourceAccessException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "O serviço de dados (Python) não está respondendo. Tente de novo em instantes.");
        }
    }

    // O FastAPI responde erro como { "detail": "mensagem" } (regra de negócio)
    // ou { "detail": [ {...}, ... ] } (422: o JSON não bate com o modelo Pydantic).
    private ResponseStatusException traduzir(HttpStatusCode status, String corpo) {
        String mensagem = null;
        try {
            JsonNode detalhe = json.readTree(corpo).path("detail");
            mensagem = detalhe.isTextual() ? detalhe.asText() : null;
        } catch (Exception e) {
            // corpo que não é JSON: fica a mensagem padrão abaixo
        }
        if (status.value() == 401) {
            // O Python recusou a chave: é configuração do servidor, não culpa de quem clicou.
            return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "O serviço de dados recusou a chave do backend. Confira KAIROS_PYTHON_CHAVE nos dois lados.");
        }
        if (status.is4xxClientError()) {
            HttpStatusCode codigo = status.value() == 422 ? HttpStatus.BAD_REQUEST : status;
            return new ResponseStatusException(codigo, mensagem != null ? mensagem : "O serviço de dados recusou os dados enviados.");
        }
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "O serviço de dados falhou ao processar o pedido.");
    }
}
