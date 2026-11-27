package com.Kairos.Backend.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.model.Servico;
import com.Kairos.Backend.repository.ServicoRepository;

@Service
public class ServicoService {

    private final ServicoRepository repository;
    private final PythonCliente python;

    public ServicoService(ServicoRepository repository, PythonCliente python){
        this.repository = repository;
        this.python = python;
    }

    public Servico buscaIdServicos(int id){
        return repository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Serviço " + id + " não encontrado."));
    }

    public List<Servico> buscaServico(){
        return repository.findAll();
    }

    // GET /api/servicos/por-cliente: cada serviço com o id do cliente dono dele.
    // Os serviços da planilha não têm contrato, então o cliente é a única ligação.
    public record DoCliente(int clienteId, String categoria, String nome) {}

    @Transactional(readOnly = true)
    public List<DoCliente> porCliente(){
        return repository.findAll().stream()
            .filter(s -> s.cliente() != null)
            .map(s -> new DoCliente(s.cliente().getId(), s.getCategoria(), s.getNome()))
            .toList();
    }

    // DELETE /api/servicos/{id}: 404 aqui; quem apaga é o Python.
    public void excluir(int id){
        buscaIdServicos(id);
        python.delete("/servicos/" + id);
    }
}
