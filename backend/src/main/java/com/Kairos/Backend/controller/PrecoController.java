package com.Kairos.Backend.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.dto.PrecoDTO;
import com.Kairos.Backend.service.PrecoService;

import jakarta.validation.Valid;

// Tabela de preços dos serviços (tela /precos). Todas as rotas exigem login; PUT só CONSULTOR (SecurityConfig).
@RestController
@RequestMapping("/api/precos")
public class PrecoController {

    private final PrecoService service;

    public PrecoController(PrecoService service) {
        this.service = service;
    }

    // GET /api/precos -> cada serviço das planilhas com o preço (null = sem preço) e quantos clientes o contratam.
    @GetMapping
    public List<PrecoDTO.Linha> listar() {
        return service.precos();
    }

    // PUT /api/precos  [{ "nome": "Link dedicado", "valorMensal": 1800 }, ...]
    // List<@Valid ...>: cada item da lista passa pela Bean Validation (nome obrigatório, preço >= 0).
    @PutMapping
    public List<PrecoDTO.Linha> salvar(@RequestBody List<PrecoDTO.@Valid Novo> precos) {
        return service.salvar(precos);
    }
}
