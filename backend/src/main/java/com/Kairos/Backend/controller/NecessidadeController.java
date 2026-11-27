package com.Kairos.Backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import com.Kairos.Backend.dto.NecessidadeDTO;
import com.Kairos.Backend.model.Necessidade;
import com.Kairos.Backend.service.NecessidadeService;

// Base de referência de necessidades por segmento e porte (tela /necessidades).
@RestController
@RequestMapping("/api/necessidades")
public class NecessidadeController {

    private final NecessidadeService service;

    public NecessidadeController(NecessidadeService service) {
        this.service = service;
    }

    @GetMapping
    public List<Necessidade> listar() {
        return service.listar();
    }

    @PostMapping
    public ResponseEntity<Necessidade> criar(@Valid @RequestBody NecessidadeDTO dados) {
        return ResponseEntity.status(201).body(service.criar(dados));
    }

    @PutMapping("/{id}")
    public Necessidade atualizar(@PathVariable int id, @Valid @RequestBody NecessidadeDTO dados) {
        return service.atualizar(id, dados);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable int id) {
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
