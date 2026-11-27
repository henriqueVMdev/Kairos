package com.Kairos.Backend.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.NecessidadeDTO;
import com.Kairos.Backend.model.Necessidade;
import com.Kairos.Backend.repository.NecessidadeRepository;

// Base de referência de necessidades (tela /necessidades). Ver model/Necessidade.
// Lê pelo JPA; cria, edita e exclui pelo Python. Os campos já chegam conferidos pelo @Valid (NecessidadeDTO).
@Service
public class NecessidadeService {

    private final NecessidadeRepository repository;
    private final PythonCliente python;

    public NecessidadeService(NecessidadeRepository repository, PythonCliente python) {
        this.repository = repository;
        this.python = python;
    }

    public List<Necessidade> listar() {
        return repository.findAllByOrderBySegmentoAscIdAsc();
    }

    public Necessidade criar(NecessidadeDTO dados) {
        return buscar(python.post("/necessidades", dados, PythonCliente.Criado.class).id());
    }

    // Editar uma necessidade faz ela deixar de ser "referência inicial": agora é da empresa (o Python marca).
    public Necessidade atualizar(int id, NecessidadeDTO dados) {
        buscar(id);
        python.put("/necessidades/" + id, dados);
        return buscar(id);
    }

    public void excluir(int id) {
        python.delete("/necessidades/" + id);
    }

    private Necessidade buscar(int id) {
        return repository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Necessidade " + id + " não encontrada."));
    }
}
