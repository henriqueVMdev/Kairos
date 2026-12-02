package com.Kairos.Backend.service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.ClienteDetalheDTO;
import com.Kairos.Backend.dto.FormulariosDTO;
import com.Kairos.Backend.dto.InsightDTO;
import com.Kairos.Backend.dto.LoteClientesDTO;
import com.Kairos.Backend.model.Cliente;
import com.Kairos.Backend.model.Consultor;
import com.Kairos.Backend.model.Contrato;
import com.Kairos.Backend.model.Servico;
import com.Kairos.Backend.model.Usuario;
import com.Kairos.Backend.repository.ClienteRepository;
import com.Kairos.Backend.repository.ConsultorRepository;
import com.Kairos.Backend.repository.ContratoRepository;
import com.Kairos.Backend.repository.InsightsRepository;
import com.Kairos.Backend.repository.ServicoRepository;
import com.Kairos.Backend.repository.UsuarioRepository;


// Service = onde ficam as regras de negócio. Este LÊ os clientes (JPA) e, para gravar, chama o Python:
// o backend só grava a tabela de usuários (regra de ouro, ver PythonCliente).
@Service
public class ClienteService {

    private final ClienteRepository repository;
    private final ContratoRepository contratoRepository;
    private final ServicoRepository servicoRepository;
    private final InsightsRepository insightsRepository;
    private final UsuarioRepository usuarioRepository;
    private final ConsultorRepository consultorRepository;
    private final PythonCliente python;

    // Injeção de dependência pelo construtor: o Spring cria os repositories e o cliente do Python e entrega aqui.
    // Os campos são final: depois de construído, o service nunca troca de dependência.
    public ClienteService(ClienteRepository repository, ContratoRepository contratoRepository,
                          ServicoRepository servicoRepository, InsightsRepository insightsRepository,
                          UsuarioRepository usuarioRepository, ConsultorRepository consultorRepository,
                          PythonCliente python){
        this.consultorRepository = consultorRepository;
        this.repository = repository;
        this.contratoRepository = contratoRepository;
        this.servicoRepository = servicoRepository;
        this.insightsRepository = insightsRepository;
        this.usuarioRepository = usuarioRepository;
        this.python = python;
    }

    public List<Cliente> listarCliente(){
        return repository.findAll();
    }

    public Cliente buscaClienteId(int id){
        // Cliente inexistente não é erro do servidor (500): é 404 (não encontrado).
        return repository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente " + id + " não encontrado."));
    }

    // POST /api/clientes/lote: a planilha validada no /upload.
    // O formato de cada linha já foi conferido pelo @Valid (LoteClientesDTO). Aqui o backend descobre QUEM enviou
    // pelo login (o front não escolhe isso) e repassa ao Python, que limpa, grava e recalcula os sinais.
    public LoteClientesDTO.Resultado enviarLote(LoteClientesDTO lote, String emailUsuario){
        Integer consultorId = usuarioRepository.findByEmail(emailUsuario)
            .map(Usuario::getConsultor)
            .map(Consultor::getId)
            .orElse(null);
        return python.post("/clientes/lote", new LoteClientesDTO.ParaPython(lote.nomeArquivo(), consultorId, lote.clientes()),
            LoteClientesDTO.Resultado.class);
    }

    // POST /api/clientes: cadastro de um cliente pela tela. O consultor responsável é o escolhido no formulário
    // (404 se não existir) ou, sem escolha, o de quem está logado. O Python grava e recusa código ou e-mail repetidos (409).
    public PythonCliente.Criado criar(FormulariosDTO.NovoCliente dados, String emailUsuario){
        Integer escolhido = dados.consultorId();
        if (escolhido != null && !consultorRepository.existsById(escolhido)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Consultor " + escolhido + " não encontrado.");
        }
        Integer responsavel = escolhido != null ? escolhido : usuarioRepository.findByEmail(emailUsuario)
            .map(Usuario::getConsultor)
            .map(Consultor::getId)
            .orElse(null);
        return python.post("/clientes", dados.comConsultor(responsavel), PythonCliente.Criado.class);
    }

    // PUT /api/clientes/{id}: 404 aqui se o cliente não existe; o resto (e-mail único, nível) o Python confere.
    public void editar(int id, FormulariosDTO.EdicaoCliente dados){
        buscaClienteId(id);
        python.put("/clientes/" + id, dados);
    }

    // DELETE /api/clientes/{id}: o Python apaga o cliente e o que depende dele (sinais, atendimentos, contratos...).
    public void excluir(int id){
        buscaClienteId(id);
        python.delete("/clientes/" + id);
    }

    // Monta a tela de detalhe: o cliente, os vizinhos de segmento, os contratos com serviços e os sinais.
    @Transactional(readOnly = true)
    public ClienteDetalheDTO detalhe(int id){
        Cliente cliente = buscaClienteId(id);

        // Posição no segmento: o faturamento de todos os clientes do mesmo segmento (inclusive este).
        // Usa o faturamento exato quando existe; senão, a referência da faixa (ver Cliente.valorComparavel).
        List<ClienteDetalheDTO.PosicaoSegmento.Ponto> pontos = repository.findBySegmento(cliente.getSegmento()).stream()
            .filter(c -> c.valorComparavel() != null)
            .map(c -> new ClienteDetalheDTO.PosicaoSegmento.Ponto(c.getId(), BigDecimal.valueOf(c.valorComparavel()),
                                                                  c.getFaixaFaturamento()))
            .toList();
        var posicao = new ClienteDetalheDTO.PosicaoSegmento(mediana(pontos), pontos);

        // Contratos e serviços: duas consultas no total, e o agrupamento é feito em memória.
        List<Contrato> contratos = contratoRepository.findByClienteIdOrderByDataInicioDescIdDesc(id);
        Map<Integer, List<Servico>> servicosPorContrato = servicoRepository
            .findByContratoIdIn(contratos.stream().map(Contrato::getId).toList()).stream()
            .collect(Collectors.groupingBy(sv -> sv.getContrato().getId()));

        List<ClienteDetalheDTO.Contrato> contratosDTO = contratos.stream()
            .map(c -> new ClienteDetalheDTO.Contrato(
                c.getId(), c.getDataInicio(), c.getValue(), c.getStatus(), c.getOrigem(),
                servicosPorContrato.getOrDefault(c.getId(), List.of()).stream()
                    .map(sv -> new ClienteDetalheDTO.Servico(sv.getId(), sv.getCategoria(), sv.getNome(), sv.getDescricao()))
                    .toList()))
            .toList();

        // Sinais do cliente, do mais grave para o mais leve (mesma ordem do painel).
        List<InsightDTO> insights = insightsRepository.findByClienteIdOrderByDataGeracaoDescIdDesc(id).stream()
            .sorted(Comparator.comparingInt(i -> PainelService.gravidade(i.getTipo())))
            .map(InsightDTO::de)
            .toList();

        List<ClienteDetalheDTO.Servico> servicosPlanilha = servicoRepository.findByClienteIdAndContratoIsNull(id).stream()
            .map(sv -> new ClienteDetalheDTO.Servico(sv.getId(), sv.getCategoria(), sv.getNome(), sv.getDescricao()))
            .toList();

        var ultimaAnalise = insightsRepository.findFirstByOrderByDataGeracaoDesc()
            .map(i -> i.getDataGeracao()).orElse(null);

        return new ClienteDetalheDTO(
            cliente.getId(), cliente.getCodigo(), cliente.getNome(),
            cliente.getConsultor() == null ? null : cliente.getConsultor().getNome(),
            cliente.getEmail(), cliente.getTelefone(), cliente.getSegmento(),
            cliente.getNivel() == null ? null : String.valueOf(cliente.getNivel()),
            cliente.getFaturamento(), cliente.getFaixaFaturamento(), cliente.getDataCadastro(),
            PainelService.ehExemplo(cliente),
            posicao, contratosDTO, servicosPlanilha, insights, ultimaAnalise);
    }

    // Mediana = o valor do meio quando a lista está ordenada (ou a média dos dois do meio).
    // Usamos mediana, e não média, porque um cliente gigante puxaria a média para cima.
    private static BigDecimal mediana(List<ClienteDetalheDTO.PosicaoSegmento.Ponto> pontos){
        List<BigDecimal> valores = pontos.stream().map(ClienteDetalheDTO.PosicaoSegmento.Ponto::valor)
            .filter(Objects::nonNull).sorted().toList();
        if (valores.isEmpty()) return null;
        int meio = valores.size() / 2;
        if (valores.size() % 2 == 1) return valores.get(meio);
        return valores.get(meio - 1).add(valores.get(meio)).divide(BigDecimal.valueOf(2));
    }
}
