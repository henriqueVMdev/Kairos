package com.Kairos.Backend.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.dto.AtendimentoDTO;
import com.Kairos.Backend.dto.BriefingDTO;
import com.Kairos.Backend.service.AtendimentoService;
import com.Kairos.Backend.service.BriefingService;

// Atendimento ao cliente: briefing da conversa e registro do que foi conversado.
// Todas as rotas da API ficam em /api/... (exigem login; regras de acesso no SecurityConfig).
@RestController
public class AtendimentoController {

    private final AtendimentoService service;
    private final BriefingService briefingService;

    public AtendimentoController(AtendimentoService service, BriefingService briefingService) {
        this.service = service;
        this.briefingService = briefingService;
    }

    // GET /api/clientes/{id}/briefing -> perfil do negócio, necessidades e riscos, roteiro da próxima conversa.
    @GetMapping("/api/clientes/{id}/briefing")
    public BriefingDTO briefing(@PathVariable int id) {
        return briefingService.montar(id);
    }

    @GetMapping("/api/clientes/{id}/atendimentos")
    public List<AtendimentoDTO> doCliente(@PathVariable int id) {
        return service.doCliente(id);
    }

    @PostMapping("/api/clientes/{id}/atendimentos")
    public ResponseEntity<AtendimentoDTO> registrar(@PathVariable int id, @RequestBody AtendimentoDTO.Novo dados,
                                                    @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(201).body(service.registrar(id, dados, jwt.getSubject()));
    }

    // PATCH /api/atendimentos/{id}/retorno  { "feito": true }
    @PatchMapping("/api/atendimentos/{id}/retorno")
    public AtendimentoDTO retorno(@PathVariable int id, @RequestBody Map<String, Boolean> dados) {
        return service.marcarRetornoFeito(id, Boolean.TRUE.equals(dados.get("feito")));
    }

    @DeleteMapping("/api/atendimentos/{id}")
    public ResponseEntity<Void> excluir(@PathVariable int id) {
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }

    // GET /api/atendimentos/retornos -> retornos atrasados e dos próximos 7 dias (Painel).
    @GetMapping("/api/atendimentos/retornos")
    public List<AtendimentoDTO> retornos() {
        return service.retornos();
    }
}
