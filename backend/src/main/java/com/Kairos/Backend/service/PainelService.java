package com.Kairos.Backend.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.InsightDTO;
import com.Kairos.Backend.dto.PainelDTO;
import com.Kairos.Backend.model.Cliente;
import com.Kairos.Backend.model.Contrato;
import com.Kairos.Backend.model.Insights;
import com.Kairos.Backend.model.Servico;
import com.Kairos.Backend.model.Telemetria;
import com.Kairos.Backend.repository.ClienteRepository;
import com.Kairos.Backend.repository.ContratoRepository;
import com.Kairos.Backend.repository.EnvioClienteRepository;
import com.Kairos.Backend.repository.InsightsRepository;
import com.Kairos.Backend.repository.ServicoRepository;
import com.Kairos.Backend.repository.TelemetriaRepository;

// Monta o resumo que a tela /painel mostra (GET /api/painel).
//
// Estratégia: busca as tabelas inteiras e faz as contas em Java com Streams.
// ponytail: simples e suficiente para alguns milhares de registros.
// Se o volume crescer muito, trocar cada conta por uma consulta agregada no banco
// (ex.: @Query("SELECT c.segmento, COUNT(c), SUM(c.faturamento) FROM Cliente c GROUP BY c.segmento")).
@Service
public class PainelService {

    // Os clientes de exemplo (DadosExemplo) usam este domínio de e-mail.
    public static final String DOMINIO_EXEMPLO = "@exemplo.kairos";

    private final ClienteRepository clienteRepository;
    private final ContratoRepository contratoRepository;
    private final ServicoRepository servicoRepository;
    private final InsightsRepository insightsRepository;
    private final TelemetriaRepository telemetriaRepository;
    private final EnvioClienteRepository envioClienteRepository;

    public PainelService(ClienteRepository clienteRepository, ContratoRepository contratoRepository,
                         ServicoRepository servicoRepository, InsightsRepository insightsRepository,
                         TelemetriaRepository telemetriaRepository, EnvioClienteRepository envioClienteRepository) {
        this.envioClienteRepository = envioClienteRepository;
        this.clienteRepository = clienteRepository;
        this.contratoRepository = contratoRepository;
        this.servicoRepository = servicoRepository;
        this.insightsRepository = insightsRepository;
        this.telemetriaRepository = telemetriaRepository;
    }

    // readOnly = true: avisa o banco que esta transação só lê (ele pode otimizar)
    // e mantém a conexão aberta enquanto lemos o cliente de cada contrato e insight.
    @Transactional(readOnly = true)
    public PainelDTO montar() {
        List<Cliente> clientes = clienteRepository.findAll();
        List<Contrato> contratos = contratoRepository.findAll();
        List<Servico> servicos = servicoRepository.findAll();
        List<Insights> insights = insightsRepository.findAllByOrderByDataGeracaoDescIdDesc();
        Map<Integer, Long> clientesPorEnvio = TelemetriaService.contagemPorEnvio(envioClienteRepository);
        List<PainelDTO.Envio> envios = telemetriaRepository.findTop5ByOrderByIdDesc().stream()
            .map(t -> PainelDTO.Envio.de(t, clientesPorEnvio.get(t.getId())))
            .toList();
        return montar(clienteRepository.existsByEmailEndingWith(DOMINIO_EXEMPLO), clientes, contratos, servicos, insights, envios);
    }

    // GET /api/painel/envio/{id}: o mesmo painel, só com os clientes que vieram naquela planilha (e o que depende
    // deles: contratos, serviços e sinais). Os números são os de HOJE desses clientes (o cliente é um só na carteira,
    // com os dados do último envio), e não os da época do envio.
    @Transactional(readOnly = true)
    public PainelDTO montarDoEnvio(int envioId) {
        Telemetria envio = telemetriaRepository.findById(envioId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Envio " + envioId + " não encontrado."));
        Set<Integer> ids = new HashSet<>(envioClienteRepository.idsDoEnvio(envioId));

        List<Cliente> clientes = clienteRepository.findAll().stream().filter(c -> ids.contains(c.getId())).toList();
        List<Contrato> contratos = contratoRepository.findAll().stream()
            .filter(c -> c.getCliente() != null && ids.contains(c.getCliente().getId())).toList();
        List<Servico> servicos = servicoRepository.findAll().stream()
            .filter(s -> s.cliente() != null && ids.contains(s.cliente().getId())).toList();
        List<Insights> insights = insightsRepository.findAllByOrderByDataGeracaoDescIdDesc().stream()
            .filter(i -> i.getCliente() != null && ids.contains(i.getCliente().getId())).toList();
        return montar(clientes.stream().anyMatch(PainelService::ehExemplo), clientes, contratos, servicos, insights,
            List.of(PainelDTO.Envio.de(envio, (long) ids.size())));
    }

    private PainelDTO montar(boolean dadosDeExemplo, List<Cliente> clientes, List<Contrato> contratos,
                             List<Servico> servicos, List<Insights> insights, List<PainelDTO.Envio> envios) {
        return new PainelDTO(
            dadosDeExemplo,
            resumoClientes(clientes),
            porSegmento(clientes),
            porFaixa(clientes),
            segmentosPorNivel(clientes),
            contratosPorMes(contratos),
            resumoContratos(contratos),
            porCategoria(servicos),
            resumoInsights(insights),
            envios,
            resumos(clientes, contratos, insights).stream().limit(10).toList()   // só os 10 maiores no painel
        );
    }

    // Todos os clientes em formato resumo (GET /api/clientes/resumo), ordenados por faturamento.
    // Usado pela tela /clientes, que filtra e pagina no navegador.
    // ponytail: devolve a carteira inteira; com dezenas de milhares de clientes, paginar aqui (Pageable).
    @Transactional(readOnly = true)
    public List<PainelDTO.ClienteResumo> resumosClientes() {
        return resumos(clienteRepository.findAll(), contratoRepository.findAll(),
                       insightsRepository.findAllByOrderByDataGeracaoDescIdDesc());
    }

    private PainelDTO.Clientes resumoClientes(List<Cliente> clientes) {
        // LinkedHashMap mantém a ordem de inserção: o JSON sai sempre A, B, C.
        Map<String, Long> porNivel = new LinkedHashMap<>();
        for (String nivel : List.of("A", "B", "C")) {
            porNivel.put(nivel, clientes.stream().filter(c -> nivel.equals(nivelTexto(c))).count());
        }
        return new PainelDTO.Clientes(clientes.size(), porNivel, somaFaturamento(clientes));
    }

    private List<PainelDTO.Segmento> porSegmento(List<Cliente> clientes) {
        // groupingBy separa a lista em grupos: { "Indústria": [c1, c5], "Comércio": [c2, c3], ... }
        Map<String, List<Cliente>> grupos = clientes.stream()
            .collect(Collectors.groupingBy(Cliente::getSegmento));

        return grupos.entrySet().stream()
            .map(g -> new PainelDTO.Segmento(g.getKey(), g.getValue().size(), somaFaturamento(g.getValue())))
            .sorted(Comparator.comparing(PainelDTO.Segmento::faturamento).reversed()) // maior faturamento primeiro
            .toList();
    }

    // Clientes por faixa de faturamento. Agrupa pelo texto da faixa e ordena pela referência numérica
    // (faixaOrdem), para o gráfico sair da menor para a maior faixa e não em ordem alfabética.
    private List<PainelDTO.Faixa> porFaixa(List<Cliente> clientes) {
        Map<String, List<Cliente>> grupos = clientes.stream()
            .filter(c -> c.getFaixaFaturamento() != null)
            .collect(Collectors.groupingBy(Cliente::getFaixaFaturamento));
        return grupos.entrySet().stream()
            .sorted(Comparator.comparing(
                (Map.Entry<String, List<Cliente>> g) -> g.getValue().get(0).getFaixaOrdem(),
                Comparator.nullsLast(Comparator.naturalOrder())))
            .map(g -> new PainelDTO.Faixa(g.getKey(), g.getValue().size()))
            .toList();
    }

    // Para cada segmento (do que tem mais clientes para o que tem menos), quantos clientes em cada nível.
    // Alimenta o gráfico de colunas empilhadas do painel.
    private List<PainelDTO.SegmentoNivel> segmentosPorNivel(List<Cliente> clientes) {
        Map<String, List<Cliente>> grupos = clientes.stream().collect(Collectors.groupingBy(Cliente::getSegmento));
        return grupos.entrySet().stream()
            .sorted(Comparator.comparing((Map.Entry<String, List<Cliente>> g) -> g.getValue().size()).reversed())
            .map(g -> {
                Map<String, Long> porNivel = new LinkedHashMap<>();
                for (String nivel : List.of("A", "B", "C")) {
                    porNivel.put(nivel, g.getValue().stream().filter(c -> nivel.equals(nivelTexto(c))).count());
                }
                return new PainelDTO.SegmentoNivel(g.getKey(), porNivel);
            })
            .toList();
    }

    // Contratos iniciados em cada um dos últimos 12 meses (meses sem contrato aparecem com zero:
    // num gráfico de tempo, pular o mês vazio esconderia a queda).
    private List<PainelDTO.Mes> contratosPorMes(List<Contrato> contratos) {
        java.time.YearMonth atual = java.time.YearMonth.now();
        List<PainelDTO.Mes> meses = new ArrayList<>();
        for (int i = 11; i >= 0; i--) {
            java.time.YearMonth mes = atual.minusMonths(i);
            // Só contratos cadastrados à mão: os automáticos da planilha nascem todos no dia do envio
            // e pareceriam uma enxurrada de vendas naquele mês.
            List<Contrato> doMes = contratos.stream()
                .filter(c -> !c.automatico())
                .filter(c -> c.getDataInicio() != null && java.time.YearMonth.from(c.getDataInicio()).equals(mes))
                .toList();
            meses.add(new PainelDTO.Mes(mes.toString(), doMes.size(), doMes.stream().mapToDouble(Contrato::getValue).sum()));
        }
        return meses;
    }

    // Cliente criado pelo DadosExemplo (e-mail @exemplo.kairos).
    public static boolean ehExemplo(Cliente cliente) {
        return cliente.getEmail() != null && cliente.getEmail().endsWith(DOMINIO_EXEMPLO);
    }

    private PainelDTO.Contratos resumoContratos(List<Contrato> contratos) {
        String[] nomes = { "Pendente", "Ativo", "Encerrado" }; // índice = código do status
        List<PainelDTO.Contratos.Status> porStatus = new ArrayList<>();
        for (int codigo = 0; codigo < nomes.length; codigo++) {
            final int status = codigo; // variável usada dentro de lambda precisa ser final
            List<Contrato> doStatus = contratos.stream().filter(c -> c.getStatus() == status).toList();
            double valor = doStatus.stream().mapToDouble(Contrato::getValue).sum();
            porStatus.add(new PainelDTO.Contratos.Status(codigo, nomes[codigo], doStatus.size(), valor));
        }
        return new PainelDTO.Contratos(contratos.size(), porStatus);
    }

    private List<PainelDTO.ServicoContagem> porCategoria(List<Servico> servicos) {
        // counting() conta quantos itens há em cada grupo: { "Consultoria": 4, "Treinamento": 2 }
        return servicos.stream()
            .collect(Collectors.groupingBy(Servico::getCategoria, Collectors.counting()))
            .entrySet().stream()
            .map(e -> new PainelDTO.ServicoContagem(e.getKey(), e.getValue()))
            .sorted(Comparator.comparing(PainelDTO.ServicoContagem::quantidade).reversed())
            .toList();
    }

    private PainelDTO.Insights resumoInsights(List<Insights> insights) {
        Map<String, Long> porTipo = new LinkedHashMap<>();
        for (String tipo : List.of("anomalia", "risco", "oportunidade")) {
            porTipo.put(tipo, insights.stream().filter(i -> tipo.equals(i.getTipo())).count());
        }
        // Ordem do painel: primeiro o mais grave (anomalia, risco, oportunidade) e, dentro do mesmo tipo,
        // o mais recente (a lista já vem do banco por data). sorted() mantém a ordem original nos empates.
        List<InsightDTO> recentes = insights.stream()
            .sorted(Comparator.comparingInt(i -> gravidade(i.getTipo())))
            .limit(8)
            .map(InsightDTO::de)
            .toList();
        return new PainelDTO.Insights(porTipo, recentes);
    }

    private List<PainelDTO.ClienteResumo> resumos(List<Cliente> clientes, List<Contrato> contratos,
                                                         List<Insights> insights) {
        // Conta, por id de cliente, quantos contratos ativos e quantos insights ele tem.
        // Fazer isso uma vez antes do loop evita varrer todos os contratos para cada cliente.
        Map<Integer, Long> ativosPorCliente = contratos.stream()
            .filter(c -> c.getStatus() == Contrato.ATIVO && c.getCliente() != null)
            .collect(Collectors.groupingBy(c -> c.getCliente().getId(), Collectors.counting()));
        // Receita mensal de cada cliente: soma dos contratos ativos (gráfico "Potencial × receita").
        Map<Integer, Double> receitaPorCliente = contratos.stream()
            .filter(c -> c.getStatus() == Contrato.ATIVO && c.getCliente() != null)
            .collect(Collectors.groupingBy(c -> c.getCliente().getId(), Collectors.summingDouble(Contrato::getValue)));
        Map<Integer, Long> insightsPorCliente = insights.stream()
            .filter(i -> i.getCliente() != null)
            .collect(Collectors.groupingBy(i -> i.getCliente().getId(), Collectors.counting()));
        // Só anomalias e riscos: são os que pedem ação e aparecem em destaque (rosa) no painel.
        Map<Integer, Long> criticosPorCliente = insights.stream()
            .filter(i -> i.getCliente() != null && gravidade(i.getTipo()) <= 1)
            .collect(Collectors.groupingBy(i -> i.getCliente().getId(), Collectors.counting()));

        return clientes.stream()
            // Maior primeiro: pelo faturamento exato ou, sem ele, pela referência da faixa.
            .sorted(Comparator.comparing(Cliente::valorComparavel, Comparator.nullsLast(Comparator.reverseOrder())))
            .map(c -> new PainelDTO.ClienteResumo(
                c.getId(), c.getCodigo(), c.getNome(),
                c.getConsultor() == null ? null : c.getConsultor().getNome(),
                c.getSegmento(), nivelTexto(c), c.getFaturamento(), c.getFaixaFaturamento(),
                ativosPorCliente.getOrDefault(c.getId(), 0L),
                insightsPorCliente.getOrDefault(c.getId(), 0L),
                criticosPorCliente.getOrDefault(c.getId(), 0L),
                receitaPorCliente.getOrDefault(c.getId(), 0.0),
                c.valorComparavel()))
            .toList();
    }

    // Quanto menor, mais grave. Tipo desconhecido vai para o fim.
    static int gravidade(String tipo) {
        return switch (tipo == null ? "" : tipo) {
            case "anomalia" -> 0;
            case "risco" -> 1;
            case "oportunidade" -> 2;
            default -> 3;
        };
    }

    private static BigDecimal somaFaturamento(List<Cliente> clientes) {
        // reduce soma um por um, começando de ZERO. Clientes sem faturamento (null) são ignorados.
        return clientes.stream()
            .map(Cliente::getFaturamento)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String nivelTexto(Cliente cliente) {
        return cliente.getNivel() == null ? null : String.valueOf(cliente.getNivel());
    }
}
