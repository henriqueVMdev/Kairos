package com.Kairos.Backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.dto.ConsultorDTO;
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

    // GET /api/consultores/resumo -> tabela da tela /consultores (carteira, contratos, sinais, envios, login).
    // Caminho fixo: o Spring prefere "/resumo" a "/{id}", então não confunde com um id.
    @GetMapping("/resumo")
    public List<ConsultorDTO.Resumo> resumo(){
        return service.resumos();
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
 // Recebe só o nome (ConsultorDTO.Novo). Antes recebia a entidade Consultor direto, e o Jackson
 // montava o objeto pelo construtor Consultor(nome, area): sem "area" no JSON, o int ficava null e dava 400.
 @PostMapping
 public ResponseEntity<Consultor> criarConsultor(@RequestBody ConsultorDTO.Novo dados){
    Consultor novoConsultor = service.salvarConsultor(new Consultor(dados.nome(), 0));
    return ResponseEntity.status(201).body(novoConsultor);
 }
 
}