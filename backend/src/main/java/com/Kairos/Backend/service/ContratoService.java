package com.Kairos.Backend.service;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.ContratoDTO;
import com.Kairos.Backend.dto.FormulariosDTO;
import com.Kairos.Backend.model.Cliente;
import com.Kairos.Backend.model.Servico;
import com.Kairos.Backend.model.Contrato;
import com.Kairos.Backend.repository.ClienteRepository;
import com.Kairos.Backend.repository.ContratoRepository;
import com.Kairos.Backend.repository.InsightsRepository;
import com.Kairos.Backend.repository.ServicoRepository;


@Service
public class ContratoService {

    private final ContratoRepository repository;
    private final ClienteRepository clienteRepository;
    private final ServicoRepository servicoRepository;
    private final InsightsRepository insightsRepository;

        public ContratoService(ContratoRepository repository, ClienteRepository clienteRepository,
                               ServicoRepository servicoRepository, InsightsRepository insightsRepository){
            this.repository = repository;
            this.clienteRepository = clienteRepository;
            this.servicoRepository = servicoRepository;
            this.insightsRepository = insightsRepository;
        }
    
    public Contrato buscaIdContrato (int id){
        // 404 em vez de 500 quando o contrato não existe (mesma explicação do ClienteService).
        Optional<Contrato> busca = repository.findById(id);
        return busca.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Contrato " + id + " não encontrado."));
    }
    
    // Devolve DTO: com a entidade, o JSON levaria o cliente inteiro dentro de cada contrato.
    @Transactional(readOnly = true)
    public List<ContratoDTO> buscarContrato(){
        return repository.findAll().stream().map(ContratoDTO::de).toList();
    }

    public Contrato salvarContrato(Contrato contrato){
        return repository.save(contrato);
    }

    // POST /api/clientes/{id}/contratos: cria um contrato para o cliente.
    @Transactional
    public ContratoDTO criarParaCliente(int clienteId, FormulariosDTO.NovoContrato dados){
        Cliente cliente = clienteRepository.findById(clienteId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente " + clienteId + " não encontrado."));
        if (dados == null || dados.valor() == null || dados.valor() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um valor maior que zero.");
        }
        int status = dados.status() == null ? Contrato.PENDENTE : validarStatus(dados.status());
        LocalDate inicio = dados.dataInicio() == null ? LocalDate.now() : dados.dataInicio();
        return ContratoDTO.de(repository.save(new Contrato(cliente, dados.valor(), status, inicio)));
    }

    // PATCH /api/contratos/{id}/status: muda só o status (PATCH = alteração parcial; PUT trocaria o contrato inteiro).
    @Transactional
    public ContratoDTO mudarStatus(int id, FormulariosDTO.Status dados){
        Contrato contrato = buscaIdContrato(id);
        if (dados == null || dados.status() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o novo status.");
        }
        contrato.setStatus(validarStatus(dados.status()));
        return ContratoDTO.de(contrato); // gravado sozinho no fim da transação (dirty checking)
    }

    // POST /api/contratos/{id}/servicos: adiciona um serviço ao contrato (e ao cliente dele).
    @Transactional
    public void adicionarServico(int contratoId, FormulariosDTO.NovoServico dados){
        Contrato contrato = buscaIdContrato(contratoId);
        if (dados == null || vazio(dados.categoria()) || vazio(dados.nome())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Categoria e nome do serviço são obrigatórios.");
        }
        // descricao é obrigatória no banco (nullable = false); vazia vira texto vazio.
        String descricao = vazio(dados.descricao()) ? "" : dados.descricao().trim();
        servicoRepository.save(new Servico(dados.categoria().trim(), dados.nome().trim(), descricao,
                                           contrato.getCliente(), contrato));
    }

    // DELETE /api/contratos/{id}: apaga o contrato, os serviços dele e os sinais sobre ele.
    // O cliente continua. Mesma ideia de ordem do ClienteService.excluir.
    @Transactional
    public void excluir(int id){
        Contrato contrato = buscaIdContrato(id);   // 404 se não existir
        insightsRepository.deleteByContratoId(id);
        servicoRepository.deleteByContratoId(id);
        repository.delete(contrato);
    }

    private static int validarStatus(int status){
        if (status < Contrato.PENDENTE || status > Contrato.ENCERRADO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status inválido. Use 0 (pendente), 1 (ativo) ou 2 (encerrado).");
        }
        return status;
    }

    private static boolean vazio(String texto){
        return texto == null || texto.isBlank();
    }
}
