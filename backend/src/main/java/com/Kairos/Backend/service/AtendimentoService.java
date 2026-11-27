package com.Kairos.Backend.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.AtendimentoDTO;
import com.Kairos.Backend.model.Atendimento;
import com.Kairos.Backend.repository.AtendimentoRepository;
import com.Kairos.Backend.repository.UsuarioRepository;

// Registro de atendimentos: o que foi conversado com o cliente, o próximo passo e quando retornar.
@Service
public class AtendimentoService {

    // A lista de retornos do Painel mostra os atrasados e os dos próximos dias.
    static final int DIAS_A_FRENTE = 7;

    private final AtendimentoRepository repository;
    private final ClienteService clienteService;
    private final UsuarioRepository usuarioRepository;
    private final PythonCliente python;

    public AtendimentoService(AtendimentoRepository repository, ClienteService clienteService,
                              UsuarioRepository usuarioRepository, PythonCliente python) {
        this.repository = repository;
        this.clienteService = clienteService;
        this.usuarioRepository = usuarioRepository;
        this.python = python;
    }

    @Transactional(readOnly = true)
    public List<AtendimentoDTO> doCliente(int clienteId) {
        clienteService.buscaClienteId(clienteId); // 404 se não existir
        return repository.findByClienteIdOrderByDataDescIdDesc(clienteId).stream().map(AtendimentoDTO::de).toList();
    }

    // POST /api/clientes/{id}/atendimentos. O texto já foi conferido pelo @Valid (AtendimentoDTO.Novo).
    // O autor sai do login (nome do consultor ligado ao usuário, ou o e-mail): o front não escolhe quem assina.
    @Transactional(readOnly = true)
    public AtendimentoDTO registrar(int clienteId, AtendimentoDTO.Novo dados, String emailUsuario) {
        clienteService.buscaClienteId(clienteId); // 404 se não existir
        String autor = usuarioRepository.findByEmail(emailUsuario)
            .map(u -> u.getConsultor() != null ? u.getConsultor().getNome() : u.getEmail())
            .orElse(emailUsuario);
        int id = python.post("/clientes/" + clienteId + "/atendimentos",
            new AtendimentoDTO.ParaPython(dados.resumo(), dados.proximoPasso(), dados.retornoEm(), autor),
            PythonCliente.Criado.class).id();
        return AtendimentoDTO.de(buscar(id));
    }

    // PATCH /api/atendimentos/{id}/retorno: o retorno combinado foi feito (sai da lista do Painel).
    @Transactional(readOnly = true)
    public AtendimentoDTO marcarRetornoFeito(int id, boolean feito) {
        buscar(id);
        python.patch("/atendimentos/" + id + "/retorno", java.util.Map.of("feito", feito));
        return AtendimentoDTO.de(buscar(id));
    }

    public void excluir(int id) {
        buscar(id);
        python.delete("/atendimentos/" + id);
    }

    // Retornos em aberto: atrasados e os dos próximos DIAS_A_FRENTE dias.
    @Transactional(readOnly = true)
    public List<AtendimentoDTO> retornos() {
        return repository.findByRetornoFeitoFalseAndRetornoEmLessThanEqualOrderByRetornoEmAsc(LocalDate.now().plusDays(DIAS_A_FRENTE))
            .stream().map(AtendimentoDTO::de).toList();
    }

    private Atendimento buscar(int id) {
        return repository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Atendimento " + id + " não encontrado."));
    }
}
