package com.Kairos.Backend.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.AtendimentoDTO;
import com.Kairos.Backend.model.Atendimento;
import com.Kairos.Backend.model.Cliente;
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

    public AtendimentoService(AtendimentoRepository repository, ClienteService clienteService, UsuarioRepository usuarioRepository) {
        this.repository = repository;
        this.clienteService = clienteService;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional(readOnly = true)
    public List<AtendimentoDTO> doCliente(int clienteId) {
        clienteService.buscaClienteId(clienteId); // 404 se não existir
        return repository.findByClienteIdOrderByDataDescIdDesc(clienteId).stream().map(AtendimentoDTO::de).toList();
    }

    // emailUsuario: quem está logado (vem do token). O atendimento leva o nome do consultor dele, ou o e-mail.
    @Transactional
    public AtendimentoDTO registrar(int clienteId, AtendimentoDTO.Novo dados, String emailUsuario) {
        Cliente cliente = clienteService.buscaClienteId(clienteId);
        if (dados == null || dados.resumo() == null || dados.resumo().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escreva o que foi conversado.");
        }
        if (dados.resumo().length() > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O resumo passou de 1.000 caracteres.");
        }
        String proximo = dados.proximoPasso() == null || dados.proximoPasso().isBlank() ? null : dados.proximoPasso().trim();
        if (proximo != null && proximo.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O próximo passo passou de 255 caracteres.");
        }
        String autor = usuarioRepository.findByEmail(emailUsuario)
            .map(u -> u.getConsultor() != null ? u.getConsultor().getNome() : u.getEmail())
            .orElse(emailUsuario);
        Atendimento novo = repository.save(new Atendimento(cliente, autor, dados.resumo().trim(), proximo, dados.retornoEm()));
        return AtendimentoDTO.de(novo);
    }

    // PATCH /api/atendimentos/{id}/retorno: o retorno combinado foi feito (sai da lista do Painel).
    @Transactional
    public AtendimentoDTO marcarRetornoFeito(int id, boolean feito) {
        Atendimento a = buscar(id);
        a.setRetornoFeito(feito);
        return AtendimentoDTO.de(a);
    }

    @Transactional
    public void excluir(int id) {
        repository.delete(buscar(id));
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
