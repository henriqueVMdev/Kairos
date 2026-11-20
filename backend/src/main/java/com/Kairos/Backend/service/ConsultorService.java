package com.Kairos.Backend.service;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.ConsultorDTO;
import com.Kairos.Backend.model.Cliente;
import com.Kairos.Backend.model.Consultor;
import com.Kairos.Backend.model.Contrato;
import com.Kairos.Backend.model.Telemetria;
import com.Kairos.Backend.model.Usuario;
import com.Kairos.Backend.repository.ClienteRepository;
import com.Kairos.Backend.repository.ConsultorRepository;
import com.Kairos.Backend.repository.ContratoRepository;
import com.Kairos.Backend.repository.InsightsRepository;
import com.Kairos.Backend.repository.TelemetriaRepository;
import com.Kairos.Backend.repository.UsuarioRepository;

@Service
public class ConsultorService { // service ficam as regras de negocio e comunicam com o repository que comunica com o banco de dados

    private final ConsultorRepository repository;
    private final ClienteRepository clienteRepository;
    private final ContratoRepository contratoRepository;
    private final InsightsRepository insightsRepository;
    private final TelemetriaRepository telemetriaRepository;
    private final UsuarioRepository usuarioRepository;
        public ConsultorService(ConsultorRepository repository, ClienteRepository clienteRepository,
                                ContratoRepository contratoRepository, InsightsRepository insightsRepository,
                                TelemetriaRepository telemetriaRepository, UsuarioRepository usuarioRepository){
            this.repository = repository;
            this.clienteRepository = clienteRepository;
            this.contratoRepository = contratoRepository;
            this.insightsRepository = insightsRepository;
            this.telemetriaRepository = telemetriaRepository;
            this.usuarioRepository = usuarioRepository;
        }

    public Consultor buscaIdConsultor(int id){
        Optional <Consultor> busca = repository.findById(id);
        Consultor consultorId = busca.orElseThrow();
        return consultorId;
    }

    public List<Consultor> listarConsultor(){
        return repository.findAll();
    }

    // Validação antes de salvar: sem ela, um nome vazio virava erro 500 do banco (coluna nullable = false).
    public Consultor salvarConsultor(Consultor consultor){
        if (consultor == null || consultor.getNome() == null || consultor.getNome().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o nome do consultor.");
        }
        consultor.setNome(consultor.getNome().trim());
        // A planilha liga cliente a consultor PELO NOME (ClienteService.salvarLote).
        // Dois consultores com o mesmo nome deixariam essa ligação ambígua.
        if (repository.findFirstByNomeIgnoreCase(consultor.getNome()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Já existe um consultor com esse nome.");
        }
        return repository.save(consultor);
    }

    // GET /api/consultores/resumo -> tabela da tela /consultores.
    // Mesma ideia do PainelService.resumos: busca tudo uma vez e agrupa por id do consultor em mapas,
    // em vez de fazer uma consulta ao banco para cada consultor (o famoso problema "N+1").
    // @Transactional(readOnly = true): mantém a conexão aberta enquanto lemos cliente.getConsultor() etc.
    @Transactional(readOnly = true)
    public List<ConsultorDTO.Resumo> resumos(){
        List<Cliente> clientes = clienteRepository.findAll();

        // id do consultor -> clientes dele
        Map<Integer, List<Cliente>> clientesPorConsultor = clientes.stream()
            .filter(c -> c.getConsultor() != null)
            .collect(Collectors.groupingBy(c -> c.getConsultor().getId()));

        // id do consultor -> contratos ATIVOS dos clientes dele
        Map<Integer, Long> ativos = contratoRepository.findAll().stream()
            .filter(c -> c.getStatus() == Contrato.ATIVO && c.getCliente() != null && c.getCliente().getConsultor() != null)
            .collect(Collectors.groupingBy(c -> c.getCliente().getConsultor().getId(), Collectors.counting()));

        // id do consultor -> sinais críticos (anomalia ou risco) dos clientes dele
        Map<Integer, Long> criticos = insightsRepository.findAll().stream()
            .filter(i -> i.getCliente() != null && i.getCliente().getConsultor() != null
                         && PainelService.gravidade(i.getTipo()) <= 1)
            .collect(Collectors.groupingBy(i -> i.getCliente().getConsultor().getId(), Collectors.counting()));

        // id do consultor -> envios de planilha dele
        Map<Integer, List<Telemetria>> envios = telemetriaRepository.findAll().stream()
            .filter(t -> t.consultor() != null)
            .collect(Collectors.groupingBy(t -> t.consultor().getId()));

        // id do consultor -> e-mail de login. toMap com (a, b) -> a: se houver dois usuários, fica o primeiro.
        Map<Integer, String> logins = usuarioRepository.findAll().stream()
            .filter(u -> u.getConsultor() != null)
            .collect(Collectors.toMap(u -> u.getConsultor().getId(), Usuario::getEmail, (a, b) -> a));

        return repository.findAll().stream()
            .sorted(Comparator.comparing(Consultor::getNome, String.CASE_INSENSITIVE_ORDER))
            .map(c -> {
                List<Cliente> carteira = clientesPorConsultor.getOrDefault(c.getId(), List.of());
                List<Telemetria> enviosDele = envios.getOrDefault(c.getId(), List.of());
                return new ConsultorDTO.Resumo(
                    c.getId(),
                    c.getNome(),
                    carteira.size(),
                    contarPorNivel(carteira),
                    ativos.getOrDefault(c.getId(), 0L),
                    criticos.getOrDefault(c.getId(), 0L),
                    enviosDele.size(),
                    enviosDele.stream().map(Telemetria::getDataUpload).max(Comparator.naturalOrder()).orElse(null),
                    logins.get(c.getId()));
            })
            .toList();
    }

    // {"A": 2, "B": 0, "C": 1}: sempre as três chaves, na ordem, para a tela não precisar tratar ausência.
    private static Map<String, Long> contarPorNivel(List<Cliente> carteira){
        Map<String, Long> contagem = carteira.stream()
            .filter(c -> c.getNivel() != null)
            .collect(Collectors.groupingBy(c -> String.valueOf(c.getNivel()), Collectors.counting()));
        Map<String, Long> porNivel = new LinkedHashMap<>();
        for (String nivel : List.of("A", "B", "C")) {
            porNivel.put(nivel, contagem.getOrDefault(nivel, 0L));
        }
        return porNivel;
    }
}
