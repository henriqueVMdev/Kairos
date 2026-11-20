package com.Kairos.Backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.model.Consultor;
import com.Kairos.Backend.service.ConsultorService;

@RestController
// Todas as rotas da API ficam em /api/... (é o caminho liberado provisoriamente no SecurityConfig).
@RequestMapping("/api/consultores")

public class ConsultorController{   // Controller recebe as requisições HTTP

    private final ConsultorService service;
        public ConsultorController(ConsultorService service){
            this.service = service;
        }

    @GetMapping("/{id}")
    public Consultor buscarId(@PathVariable int id){
        return service.buscaIdConsultor(id);
    }

    // Antes era @GetMapping("/{}"): "{}" não é um caminho válido. Sem caminho, a lista responde na raiz do controller (GET /api/...).
    @GetMapping
   public List<Consultor> buscarConsultor(){
    return service.listarConsultor();
   }

 // Antes era @PostMapping("/{id}"): na criação ainda não existe id (o banco gera). O POST vai na raiz do controller.
 @PostMapping
 public ResponseEntity<Consultor> criarConsultor(@RequestBody Consultor consultor){
    Consultor novoConsultor = service.salvarConsultor(consultor);
    return ResponseEntity.status(201).body(novoConsultor);
 }
 
}