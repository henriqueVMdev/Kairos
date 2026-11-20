package com.Kairos.Backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.model.Servico;
import com.Kairos.Backend.service.ServicoService;


@RestController 
// Todas as rotas da API ficam em /api/... (exigem login; regras de acesso no SecurityConfig).
@RequestMapping("/api/servicos")
public class ServicoController {

    private final ServicoService service;
        public ServicoController(ServicoService service){
            this.service = service;
        }
    
    // GET /api/servicos/por-cliente -> [{ clienteId, categoria, nome }] (pipeline Python).
    // Caminho fixo: o Spring prefere "/por-cliente" a "/{id}".
    @GetMapping("/por-cliente")
    public List<ServicoService.DoCliente> porCliente(){
        return service.porCliente();
    }

    @GetMapping("/{id}")
    public Servico listarId(@PathVariable int id){
        return service.buscaIdServicos(id);
    }

    // Antes era @GetMapping("/{}"): "{}" não é um caminho válido. Sem caminho, a lista responde na raiz do controller (GET /api/...).
    @GetMapping
    public List<Servico> listarServico(){
        return service.buscaServico();
    }

    // Antes era @PostMapping("/{id}"): na criação ainda não existe id (o banco gera). O POST vai na raiz do controller.
    @PostMapping
    public ResponseEntity<Servico> criarServico(@RequestBody Servico servico){
        Servico novoServico = service.saveService(servico);
        // 201 = Created. Antes era 204 (No Content = resposta sem corpo), que não combina com devolver o objeto criado.
        return ResponseEntity.status(201).body(novoServico);
    }

    // DELETE /api/servicos/{id} -> 204 No Content (apagou, não há o que devolver).
    // Só CONSULTOR: o SecurityConfig exige SCOPE_CONSULTOR para tudo que não é GET.
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable int id){
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
