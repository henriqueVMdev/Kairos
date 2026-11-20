package com.Kairos.Backend.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.service.ReceitaPlanilhaService;

// Tabela de preços dos serviços (tela /precos). Todas as rotas exigem login; PUT só CONSULTOR (SecurityConfig).
@RestController
@RequestMapping("/api/precos")
public class PrecoController {

    private final ReceitaPlanilhaService service;

    public PrecoController(ReceitaPlanilhaService service) {
        this.service = service;
    }

    // GET /api/precos -> cada serviço das planilhas com o preço (null = sem preço) e quantos clientes o contratam.
    @GetMapping
    public List<ReceitaPlanilhaService.Preco> listar() {
        return service.precos();
    }

    // PUT /api/precos  [{ "nome": "Link dedicado", "valorMensal": 1800 }, ...]
    // Grava e recalcula na hora a receita estimada de toda a carteira.
    @PutMapping
    public List<ReceitaPlanilhaService.Preco> salvar(@RequestBody List<ReceitaPlanilhaService.NovoPreco> precos) {
        return service.salvarPrecos(precos);
    }
}
