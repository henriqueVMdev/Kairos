package com.Kairos.Backend.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.ContratoDTO;
import com.Kairos.Backend.dto.FormulariosDTO;
import com.Kairos.Backend.model.Contrato;
import com.Kairos.Backend.repository.ClienteRepository;
import com.Kairos.Backend.repository.ContratoRepository;

// Contratos: leitura aqui (JPA); criação, mudança de status e exclusão pelo Python.
// Depois que o Python grava, o backend relê o contrato e devolve no formato de sempre (ContratoDTO).
@Service
public class ContratoService {

    private final ContratoRepository repository;
    private final ClienteRepository clienteRepository;
    private final PythonCliente python;

    public ContratoService(ContratoRepository repository, ClienteRepository clienteRepository, PythonCliente python){
        this.repository = repository;
        this.clienteRepository = clienteRepository;
        this.python = python;
    }

    public Contrato buscaIdContrato(int id){
        // 404 em vez de 500 quando o contrato não existe.
        return repository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Contrato " + id + " não encontrado."));
    }

    // Devolve DTO: com a entidade, o JSON levaria o cliente inteiro dentro de cada contrato.
    @Transactional(readOnly = true)
    public List<ContratoDTO> buscarContrato(){
        return repository.findAll().stream().map(ContratoDTO::de).toList();
    }

    // POST /api/clientes/{id}/contratos. Valor e status já conferidos pelo @Valid (FormulariosDTO.NovoContrato).
    @Transactional(readOnly = true)
    public ContratoDTO criarParaCliente(int clienteId, FormulariosDTO.NovoContrato dados){
        if (!clienteRepository.existsById(clienteId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente " + clienteId + " não encontrado.");
        }
        int id = python.post("/clientes/" + clienteId + "/contratos", dados, PythonCliente.Criado.class).id();
        return ContratoDTO.de(buscaIdContrato(id));
    }

    // PATCH /api/contratos/{id}/status. O Python recusa (400) mudar contrato automático, que vem da planilha.
    @Transactional(readOnly = true)
    public ContratoDTO mudarStatus(int id, FormulariosDTO.Status dados){
        buscaIdContrato(id);
        python.patch("/contratos/" + id + "/status", dados);
        return ContratoDTO.de(buscaIdContrato(id));
    }

    // POST /api/contratos/{id}/servicos
    public void adicionarServico(int contratoId, FormulariosDTO.NovoServico dados){
        buscaIdContrato(contratoId);
        python.post("/contratos/" + contratoId + "/servicos", dados, PythonCliente.Criado.class);
    }

    // DELETE /api/contratos/{id}: o Python apaga o contrato, os serviços e os sinais dele.
    public void excluir(int id){
        buscaIdContrato(id);
        python.delete("/contratos/" + id);
    }
}
