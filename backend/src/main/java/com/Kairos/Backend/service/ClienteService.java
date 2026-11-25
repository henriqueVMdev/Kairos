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
import com.Kairos.Backend.model.Telemetria;
import com.Kairos.Backend.model.Usuario;
import com.Kairos.Backend.repository.AtendimentoRepository;
import com.Kairos.Backend.repository.ClienteRepository;
import com.Kairos.Backend.repository.ConsultorRepository;
import com.Kairos.Backend.repository.ContratoRepository;
import com.Kairos.Backend.repository.InsightsRepository;
import com.Kairos.Backend.repository.ServicoRepository;
import com.Kairos.Backend.repository.TelemetriaRepository;
import com.Kairos.Backend.repository.UsuarioRepository;


@Service  // service são onde ficam as regras do negocio

public class ClienteService {

    private final ClienteRepository repository;
    private final ConsultorRepository consultorRepository;
    private final TelemetriaRepository telemetriaRepository;
    private final ContratoRepository contratoRepository;
    private final ServicoRepository servicoRepository;
    private final InsightsRepository insightsRepository;
    private final UsuarioRepository usuarioRepository;
    private final ReceitaPlanilhaService receitaPlanilha;
    private final AtendimentoRepository atendimentoRepository;

        // Injeção de dependência pelo construtor: o Spring cria os repositories e entrega aqui.
        public ClienteService(ClienteRepository repository, ConsultorRepository consultorRepository,
                              TelemetriaRepository telemetriaRepository, ContratoRepository contratoRepository,
                              ServicoRepository servicoRepository, InsightsRepository insightsRepository,
                              UsuarioRepository usuarioRepository, ReceitaPlanilhaService receitaPlanilha,
                              AtendimentoRepository atendimentoRepository){
            this.repository = repository;
            this.consultorRepository = consultorRepository;
            this.telemetriaRepository = telemetriaRepository;
            this.contratoRepository = contratoRepository;
            this.servicoRepository = servicoRepository;
            this.insightsRepository = insightsRepository;
            this.usuarioRepository = usuarioRepository;
            this.receitaPlanilha = receitaPlanilha;
            this.atendimentoRepository = atendimentoRepository;
        }

    public List<Cliente> listarCliente(){
    return repository.findAll();
    }

    public Cliente buscaClienteId(int id){
        // orElseThrow() sozinho lança NoSuchElementException, que vira erro 500 (erro do servidor).
        // Cliente inexistente não é erro do servidor: é 404 (não encontrado). O ResponseStatusException diz isso ao Spring.
        return repository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente " + id + " não encontrado."));
    }

    public Cliente salvarCliente(Cliente cliente){
        return repository.save(cliente);
    }

    // DELETE /api/clientes/{id}: apaga o cliente e tudo o que depende dele.
    // A ordem importa por causa das chaves estrangeiras: quem aponta para o cliente sai primeiro.
    //   sinais (apontam para cliente e contrato) -> serviços (cliente e contrato) -> contratos (cliente) -> cliente
    // @Transactional: ou apaga tudo, ou nada. Se der erro no meio, o banco desfaz (rollback)
    // e não sobra contrato "órfão" sem cliente.
    @Transactional
    public void excluir(int id){
        Cliente cliente = buscaClienteId(id);   // 404 se não existir
        insightsRepository.deleteByClienteId(id);
        atendimentoRepository.deleteByClienteId(id);
        servicoRepository.deleteByClienteId(id);
        contratoRepository.deleteByClienteId(id);
        repository.delete(cliente);
    }

    // Recebe a planilha validada no /upload e grava no banco.
    //
    // @Transactional: tudo aqui dentro acontece numa transação só.
    // Se der erro no cliente 500 de 1000, NADA é gravado (rollback). Sem isso, ficaria metade salva.
    @Transactional
    // emailUsuario: quem está logado (vem do token, ver ClienteController.enviarPlanilha).
    public LoteClientesDTO.Resultado salvarLote(LoteClientesDTO lote, String emailUsuario){
        if (lote == null || lote.clientes() == null || lote.clientes().isEmpty()) {
            // 400 = Bad Request: o problema está no que foi enviado.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A planilha enviada não tem clientes.");
        }

        // Quem enviou = o consultor ligado ao usuário logado (Usuario.consultor).
        // Se o usuário não tem consultor ligado, cai no primeiro consultor cadastrado, como antes do login existir.
        Consultor quemEnviou = usuarioRepository.findByEmail(emailUsuario)
            .map(Usuario::getConsultor)
            .or(() -> consultorRepository.findFirstByOrderByIdAsc())
            .orElseGet(() -> consultorRepository.save(new Consultor("Consultor padrão", 0)));

        // Cache dos consultores por nome: a planilha repete o mesmo consultor em muitas linhas,
        // e assim buscamos cada nome no banco uma vez só.
        Map<String, Consultor> consultores = new java.util.HashMap<>();

        int criados = 0;
        int atualizados = 0;
        int numero = 0;

        for (LoteClientesDTO.Linha linha : lote.clientes()) {
            numero++;

            // O frontend já valida, mas a API nunca confia só no frontend:
            // alguém pode chamar a API direto (Postman, script). Validamos o mínimo que o banco exige.
            if (vazio(linha.codigo()) || vazio(linha.segmento()) || vazio(linha.consultor())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cliente " + numero + " do envio: código, consultor e segmento são obrigatórios.");
            }
            String codigo = linha.codigo().trim();

            // Upsert pelo código: se o código já existe, atualiza; senão, cria.
            // Reenviar a mesma planilha não duplica ninguém.
            Cliente cliente = repository.findByCodigo(codigo).orElse(null);
            if (cliente == null) {
                cliente = new Cliente(0, null, null, null, null); // id 0 = novo; o banco gera o id de verdade
                cliente.setCodigo(codigo);
                criados++;
            } else {
                atualizados++;
            }

            // A planilha da empresa pode não ter nome. Cliente novo sem nome: o código vira o nome de exibição.
            // Cliente que já existe: mantém o nome que tem (pode ter sido editado na tela) em vez de apagar.
            if (!vazio(linha.nome())) cliente.setNome(linha.nome().trim());
            else if (cliente.getNome() == null) cliente.setNome("Cliente " + codigo);
            cliente.setSegmento(linha.segmento().trim());
            cliente.setNivel(vazio(linha.nivel()) ? null : Character.toUpperCase(linha.nivel().trim().charAt(0)));
            cliente.setFaixaFaturamento(vazio(linha.faixaFaturamento()) ? null : linha.faixaFaturamento().trim());
            cliente.setFaturamento(linha.faturamento());
            if (!vazio(linha.email())) {
                String email = linha.email().trim().toLowerCase();
                // O e-mail é único no banco (Cliente.email). Planilha suja costuma repetir o mesmo e-mail de contato
                // em dois clientes; sem esta checagem o banco recusaria e o envio inteiro viraria erro 500 sem explicação.
                // Mesma regra do editar(): 409 com a mensagem dizendo qual cliente e qual e-mail.
                int idAtual = cliente.getId();   // 0 para cliente novo; a lambda precisa de uma variável "final"
                repository.findByEmailIgnoreCase(email)
                    .filter(outro -> outro.getId() != idAtual)
                    .ifPresent(outro -> {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Cliente " + codigo + ": o e-mail " + email
                            + " já é do cliente " + outro.getCodigo() + ". Cada cliente precisa de um e-mail diferente (ou deixe em branco).");
                    });
                cliente.setEmail(email);
            }
            if (!vazio(linha.telefone())) cliente.setTelefone(linha.telefone().trim());

            String nomeConsultor = linha.consultor().trim();
            cliente.setConsultor(consultores.computeIfAbsent(nomeConsultor.toLowerCase(),
                chave -> consultorRepository.findFirstByNomeIgnoreCase(nomeConsultor)
                    .orElseGet(() -> consultorRepository.save(new Consultor(nomeConsultor, 0)))));
            cliente = repository.save(cliente);

            // Serviços contratados: a planilha é a fonte da verdade, então substitui a lista anterior.
            // Só mexe nos serviços SEM contrato (os da planilha); os ligados a contratos, criados na tela, ficam.
            servicoRepository.deleteByClienteIdAndContratoIsNull(cliente.getId());
            if (linha.servicos() != null) {
                for (String servico : linha.servicos()) {
                    if (vazio(servico)) continue;
                    // categoria = nome do serviço: é por ela que o painel conta "serviços mais contratados".
                    servicoRepository.save(new Servico(servico.trim(), servico.trim(), "", cliente, null));
                }
            }

            // Receita do cliente da planilha: o "Valor mensal" que veio nela ou, sem ele, a estimativa
            // pelos preços dos serviços (ver ReceitaPlanilhaService).
            receitaPlanilha.sincronizar(cliente, linha.valorMensal() == null ? null : linha.valorMensal().doubleValue());
        }

        // Registra o envio na telemetria: aparece no bloco "Últimos envios" do painel.
        Telemetria envio = new Telemetria();
        envio.setNomeArquivo(vazio(lote.nomeArquivo()) ? "planilha" : lote.nomeArquivo());
        envio.setRegistrosProcessados(lote.clientes().size());
        envio.setStatus("PROCESSADO");
        envio.setConsultor(quemEnviou);
        telemetriaRepository.save(envio);

        return new LoteClientesDTO.Resultado(criados, atualizados);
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

    // PUT /api/clientes/{id}: atualiza os dados do cliente depois de validar cada campo.
    @Transactional
    public void editar(int id, FormulariosDTO.EdicaoCliente dados){
        Cliente cliente = buscaClienteId(id);
        if (dados == null || vazio(dados.nome()) || vazio(dados.segmento())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nome e segmento são obrigatórios.");
        }
        // E-mail é opcional (a planilha da empresa não traz), mas, se vier, precisa ser válido e único.
        String email = vazio(dados.email()) ? null : dados.email().trim().toLowerCase();
        if (email != null && !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "E-mail inválido. Use o formato nome@dominio.com.");
        }
        // 409 = Conflict: o pedido é válido, mas bate com outro registro que já existe.
        if (email != null) {
            repository.findByEmailIgnoreCase(email)
                .filter(outro -> outro.getId() != id)
                .ifPresent(outro -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Já existe outro cliente com o e-mail " + email + ".");
                });
        }
        String nivel = vazio(dados.nivel()) ? null : dados.nivel().trim().toUpperCase();
        if (nivel != null && !nivel.matches("[ABC]")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nível inválido. Use A, B ou C.");
        }
        if (dados.faturamento() != null && dados.faturamento().signum() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Faturamento não pode ser negativo.");
        }

        cliente.setNome(dados.nome().trim());
        cliente.setEmail(email);
        cliente.setTelefone(vazio(dados.telefone()) ? null : dados.telefone().trim());
        cliente.setSegmento(dados.segmento().trim());
        cliente.setNivel(nivel == null ? null : nivel.charAt(0));
        cliente.setFaturamento(dados.faturamento());
        cliente.setFaixaFaturamento(vazio(dados.faixaFaturamento()) ? null : dados.faixaFaturamento().trim());
        // Não precisa chamar save(): dentro de @Transactional, o JPA percebe que o objeto mudou
        // e grava sozinho no fim do método (isso se chama "dirty checking").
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

    private static boolean vazio(String texto){
        return texto == null || texto.isBlank();
    }
}
