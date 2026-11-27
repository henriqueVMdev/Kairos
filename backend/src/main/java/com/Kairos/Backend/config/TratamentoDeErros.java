package com.Kairos.Backend.config;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Tratamento CENTRALIZADO de erros: toda exceção que sai de um controller passa por aqui
// e vira uma resposta JSON no mesmo formato, com o código HTTP certo:
//
//   { "status": 400, "erro": "Bad Request", "mensagem": "Revise os campos: ...",
//     "campos": { "clientes[2].email": "e-mail inválido" }, "caminho": "/api/clientes/lote",
//     "momento": "2026-11-25T21:40:00" }
//
// Os services só lançam a exceção (ResponseStatusException com o código e a mensagem);
// nenhum controller precisa de try/catch. O front lê sempre o campo "mensagem".
// O stack trace NUNCA vai na resposta: ele revelaria detalhes internos do servidor.
@RestControllerAdvice
public class TratamentoDeErros {

    private static final Logger log = LoggerFactory.getLogger(TratamentoDeErros.class);

    // Regras de negócio e respostas do serviço Python: o código e a mensagem já vêm prontos.
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, Object>> status(ResponseStatusException e, HttpServletRequest req) {
        return corpo(e.getStatusCode(), e.getReason(), null, req);
    }

    // Bean Validation: @Valid num @RequestBody com campo fora da regra (@NotBlank, @Email, @Size...).
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> validacao(MethodArgumentNotValidException e, HttpServletRequest req) {
        Map<String, String> campos = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> campos.putIfAbsent(f.getField(), f.getDefaultMessage()));
        return corpo(HttpStatus.BAD_REQUEST, "Revise os campos: " + resumo(campos), campos, req);
    }

    // Bean Validation em parâmetros e listas (ex.: List<@Valid NovoPreco> no corpo).
    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<Map<String, Object>> validacaoDeParametro(HandlerMethodValidationException e, HttpServletRequest req) {
        Map<String, String> campos = new LinkedHashMap<>();
        e.getAllErrors().forEach(erro -> {
            String campo = erro instanceof org.springframework.validation.FieldError f ? f.getField() : "corpo";
            campos.putIfAbsent(campo, erro.getDefaultMessage());
        });
        return corpo(HttpStatus.BAD_REQUEST, "Revise os campos: " + resumo(campos), campos, req);
    }

    // JSON quebrado ou com tipo errado ("valor": "abc" num campo numérico).
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, Object>> jsonInvalido(HttpMessageNotReadableException e, HttpServletRequest req) {
        return corpo(HttpStatus.BAD_REQUEST, "O corpo da requisição não é um JSON válido para esta rota.", null, req);
    }

    // /api/clientes/abc: o id precisa ser número.
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<Map<String, Object>> tipoErrado(MethodArgumentTypeMismatchException e, HttpServletRequest req) {
        return corpo(HttpStatus.BAD_REQUEST, "Valor inválido para " + e.getName() + ".", null, req);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<Map<String, Object>> rotaInexistente(NoResourceFoundException e, HttpServletRequest req) {
        return corpo(HttpStatus.NOT_FOUND, "Rota não encontrada.", null, req);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<Map<String, Object>> metodoErrado(HttpRequestMethodNotSupportedException e, HttpServletRequest req) {
        return corpo(HttpStatus.METHOD_NOT_ALLOWED, "Esta rota não aceita " + e.getMethod() + ".", null, req);
    }

    // Qualquer outra coisa é erro do servidor: a causa vai para o log, e o cliente recebe uma mensagem genérica.
    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String, Object>> inesperado(Exception e, HttpServletRequest req) {
        log.error("Erro inesperado em {} {}", req.getMethod(), req.getRequestURI(), e);
        return corpo(HttpStatus.INTERNAL_SERVER_ERROR, "Erro inesperado no servidor. Tente de novo em instantes.", null, req);
    }

    // Usado também pelo SecurityConfig (401 e 403), que responde antes de chegar a um controller.
    static void escrever(HttpServletResponse resp, HttpServletRequest req, HttpStatus status, String mensagem) throws IOException {
        resp.setStatus(status.value());
        resp.setContentType(MediaType.APPLICATION_JSON_VALUE);
        resp.setCharacterEncoding("UTF-8");
        resp.getWriter().write("{\"status\":" + status.value() + ",\"erro\":\"" + status.getReasonPhrase()
            + "\",\"mensagem\":\"" + mensagem.replace("\"", "\\\"") + "\",\"caminho\":\"" + req.getRequestURI() + "\"}");
    }

    private static ResponseEntity<Map<String, Object>> corpo(HttpStatusCode status, String mensagem,
                                                            Map<String, String> campos, HttpServletRequest req) {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("status", status.value());
        corpo.put("erro", status instanceof HttpStatus s ? s.getReasonPhrase() : String.valueOf(status.value()));
        corpo.put("mensagem", mensagem);
        if (campos != null && !campos.isEmpty()) {
            corpo.put("campos", campos);
        }
        corpo.put("caminho", req.getRequestURI());
        corpo.put("momento", LocalDateTime.now().withNano(0).toString());
        return ResponseEntity.status(status).body(corpo);
    }

    // "codigo: obrigatório; email: e-mail inválido" (os 3 primeiros, para a mensagem não virar um parágrafo).
    private static String resumo(Map<String, String> campos) {
        return String.join("; ", campos.entrySet().stream().limit(3).map(c -> c.getKey() + ": " + c.getValue()).toList());
    }
}
