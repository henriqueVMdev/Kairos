package com.Kairos.Backend.controller;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.service.PythonCliente;

// GET /api/saude -> rota aberta (sem login) que só responde "ok".
//
// Para que serve: no plano gratuito do Render os serviços dormem após 15 minutos sem acesso, e a primeira chamada leva
// de 20 a 60 segundos. A tela de login chama esta rota assim que abre: o backend acorda enquanto a pessoa digita o
// e-mail e a senha, e aproveita para acordar o Python (o "Criar conta" e as gravações dependem dele).
// O workflow manter-acordado.yml também chama esta rota.
@RestController
@RequestMapping("/api/saude")
public class SaudeController {

    private final PythonCliente python;

    public SaudeController(PythonCliente python) {
        this.python = python;
    }

    @GetMapping
    public Map<String, String> saude() {
        // Em segundo plano: a resposta não espera o Python acordar. Se ele não responder, tudo bem: era só o "toque".
        CompletableFuture.runAsync(() -> {
            try {
                python.get("/health");
            } catch (Exception e) {
                // ignorado de propósito
            }
        });
        return Map.of("status", "ok");
    }
}
