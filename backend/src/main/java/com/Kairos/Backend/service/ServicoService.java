package com.Kairos.Backend.service;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.model.Servico;
import com.Kairos.Backend.repository.ServicoRepository;

@Service
public class ServicoService {
    
    private final ServicoRepository repository;
        public ServicoService(ServicoRepository repository){
            this.repository = repository;
        }
    
    public Servico buscaIdServicos(int id){
        Optional<Servico> busca = repository.findById(id);
        Servico servicoId = busca.orElseThrow();
        return servicoId;
    }

    public List<Servico> buscaServico(){
        return repository.findAll();
    }

    public Servico saveService(Servico servico){
        return repository.save(servico);
    }

    // GET /api/servicos/por-cliente: cada serviço com o id do cliente dono dele.
    // Usado pelo pipeline Python na regra de venda cruzada ("seus pares têm, este cliente não").
    // Os serviços da planilha não têm contrato, então o cliente é a única ligação.
    public record DoCliente(int clienteId, String categoria, String nome) {}

    @Transactional(readOnly = true)
    public List<DoCliente> porCliente(){
        return repository.findAll().stream()
            .filter(s -> s.cliente() != null)
            .map(s -> new DoCliente(s.cliente().getId(), s.getCategoria(), s.getNome()))
            .toList();
    }

    // DELETE /api/servicos/{id}. Nada aponta para um serviço, então é só apagar.
    public void excluir(int id){
        Servico servico = repository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Serviço " + id + " não encontrado."));
        repository.delete(servico);
    }
}
