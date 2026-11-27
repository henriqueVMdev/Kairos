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


    // DELETE /api/servicos/{id} -> 204 No Content (apagou, não há o que devolver).
    // Só CONSULTOR: o SecurityConfig exige o perfil CONSULTOR para tudo que não é GET.
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable int id){
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
