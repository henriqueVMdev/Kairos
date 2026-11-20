package com.Kairos.Backend.controller;

import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestMapping;

import com.Kairos.Backend.service.ContratoService;

// O RequestBody certo é o do Spring (lê o JSON do corpo). O do Swagger só documenta, não lê nada.
import org.springframework.web.bind.annotation.RequestBody;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import com.Kairos.Backend.dto.ContratoDTO;
import com.Kairos.Backend.dto.FormulariosDTO;
import com.Kairos.Backend.model.Contrato;


@RestController
// Todas as rotas da API ficam em /api/... (é o caminho liberado provisoriamente no SecurityConfig).
@RequestMapping("/api/contratos")

public class ContratoController {
    
    private final ContratoService service;
        public ContratoController(ContratoService service){
            this.service = service;
        }

    @GetMapping("/{id}")
    public Contrato buscarId(@PathVariable int id ){
        return service.buscaIdContrato(id);
    }

    // Antes era @GetMapping("/{}"): "{}" não é um caminho válido. Sem caminho, a lista responde na raiz do controller (GET /api/...).
    @GetMapping
    public List<ContratoDTO> buscaContrato(){
        return service.buscarContrato();
    }
    // Antes era @PostMapping("/{id}"): na criação ainda não existe id (o banco gera). O POST vai na raiz do controller.
    @PostMapping
    public ResponseEntity<Contrato> criarContrato(@RequestBody Contrato contrato){
        Contrato novoContrato = service.salvarContrato(contrato);
        return ResponseEntity.status(201).body(novoContrato);    
    }

    // PATCH /api/contratos/{id}/status  body: { "status": 1 }
    @PatchMapping("/{id}/status")
    public ContratoDTO mudarStatus(@PathVariable int id, @RequestBody FormulariosDTO.Status dados){
        return service.mudarStatus(id, dados);
    }

    // POST /api/contratos/{id}/servicos  body: { "categoria": "...", "nome": "...", "descricao": "..." }
    @PostMapping("/{id}/servicos")
    public ResponseEntity<Void> adicionarServico(@PathVariable int id, @RequestBody FormulariosDTO.NovoServico dados){
        service.adicionarServico(id, dados);
        return ResponseEntity.status(201).build();
    }

    // DELETE /api/contratos/{id} -> 204 No Content (apagou, não há o que devolver).
    // Só CONSULTOR: o SecurityConfig exige SCOPE_CONSULTOR para tudo que não é GET.
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable int id){
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
