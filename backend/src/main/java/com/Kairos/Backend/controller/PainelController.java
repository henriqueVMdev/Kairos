package com.Kairos.Backend.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.dto.PainelDTO;
import com.Kairos.Backend.service.PainelService;

// GET /api/painel -> tudo o que a tela /painel do frontend mostra, numa resposta só.
// O controller só recebe a requisição e chama o service; as contas ficam no PainelService.
@RestController
@RequestMapping("/api/painel")
public class PainelController {

    private final PainelService service;

    public PainelController(PainelService service) {
        this.service = service;
    }

    @GetMapping
    public PainelDTO painel() {
        return service.montar();
    }
}
