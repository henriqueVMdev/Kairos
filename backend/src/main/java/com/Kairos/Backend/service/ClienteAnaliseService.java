package com.Kairos.Backend.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToDoubleFunction;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.ClienteAnaliseDTO;
import com.Kairos.Backend.dto.SerieDTO;
import com.Kairos.Backend.model.Cliente;
import com.Kairos.Backend.model.Contrato;
import com.Kairos.Backend.repository.ClienteRepository;
import com.Kairos.Backend.repository.ContratoRepository;
import com.Kairos.Backend.repository.ServicoRepository;

// Análise do negócio de um cliente para a ficha (/clientes/:id). Ver ClienteAnaliseDTO.
//
// Tudo sai de dados que já existem: contratos (receita), serviços, segmento, nível, faturamento
// e as fotografias diárias (evolução). Nada é gravado aqui.
@Service
public class ClienteAnaliseService {

    // Com menos pares que isto no mesmo segmento E nível, a comparação usa o segmento inteiro.
    static final int MINIMO_PARES = 3;
    // Quantos serviços o mapa mostra no máximo.
    static final int MAXIMO_SERVICOS = 10;

    private final ClienteRepository clienteRepository;
    private final ContratoRepository contratoRepository;
    private final ServicoRepository servicoRepository;
    private final FotografiaService fotografiaService;

    public ClienteAnaliseService(ClienteRepository clienteRepository, ContratoRepository contratoRepository,
                                 ServicoRepository servicoRepository, FotografiaService fotografiaService) {
        this.clienteRepository = clienteRepository;
        this.contratoRepository = contratoRepository;
        this.servicoRepository = servicoRepository;
        this.fotografiaService = fotografiaService;
    }

    @Transactional(readOnly = true)
    public ClienteAnaliseDTO analisar(int id) {
        List<Cliente> clientes = clienteRepository.findAll();
        Cliente cliente = clientes.stream().filter(c -> c.getId() == id).findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente " + id + " não encontrado."));

        // Uma passada por contratos e serviços, agrupando por cliente (evita uma consulta por cliente).
        Map<Integer, Double> receita = new HashMap<>();
        Map<Integer, Integer> ativos = new HashMap<>();
        String origemReceita = "contratos";
        for (Contrato ct : contratoRepository.findAll()) {
            if (ct.getStatus() == Contrato.ATIVO && ct.getCliente() != null) {
                receita.merge(ct.getCliente().getId(), ct.getValue(), Double::sum);
                ativos.merge(ct.getCliente().getId(), 1, Integer::sum);
                if (ct.getCliente().getId() == id && ct.automatico()) {
                    origemReceita = Contrato.ORIGEM_ESTIMADO.equals(ct.getOrigem()) ? "estimada" : "planilha";
                }
            }
        }
        Map<Integer, Set<String>> servicos = new HashMap<>();
        servicoRepository.findAll().forEach(s -> {
            if (s.cliente() != null) {
                servicos.computeIfAbsent(s.cliente().getId(), k -> new HashSet<>()).add(s.getNome());
            }
        });
        ToDoubleFunction<Cliente> receitaDe = c -> receita.getOrDefault(c.getId(), 0.0);

        // ---------- pares ----------
        List<Cliente> doSegmento = clientes.stream().filter(c -> Objects.equals(c.getSegmento(), cliente.getSegmento())).toList();
        List<Cliente> pares = doSegmento.stream()
            .filter(c -> c.getId() != id && Objects.equals(c.getNivel(), cliente.getNivel())).toList();
        String criterio = cliente.getSegmento() + " · nível " + (cliente.getNivel() == null ? "—" : cliente.getNivel());
        if (pares.size() < MINIMO_PARES) {
            pares = doSegmento.stream().filter(c -> c.getId() != id).toList();
            criterio = cliente.getSegmento() + " · todos os níveis";
        }

        // ---------- resumo ----------
        double receitaCliente = receitaDe.applyAsDouble(cliente);
        double receitaCarteira = receita.values().stream().mapToDouble(Double::doubleValue).sum();
        Double faturamento = cliente.valorComparavel();
        Double participacao = participacaoNoFaturamento(receitaCliente, faturamento);
        Double participacaoPares = mediana(pares.stream()
            .map(p -> participacaoNoFaturamento(receitaDe.applyAsDouble(p), p.valorComparavel()))
            .filter(Objects::nonNull).toList());
        // Potencial: se ele gastasse com a gente a mesma fração do faturamento que a mediana dos pares gasta.
        double potencial = participacao != null && participacaoPares != null && participacaoPares > participacao
            ? (participacaoPares - participacao) * faturamento / 12 : 0;
        int posicaoSegmento = 1 + (int) doSegmento.stream().filter(c -> receitaDe.applyAsDouble(c) > receitaCliente).count();

        var resumo = new ClienteAnaliseDTO.Resumo(
            receitaCliente,
            origemReceita,
            receitaCarteira > 0 ? receitaCliente / receitaCarteira : 0,
            faturamento,
            cliente.getFaturamento() == null,
            participacao,
            participacaoPares,
            potencial,
            posicaoSegmento,
            doSegmento.size());

        // ---------- comparação com os pares ----------
        List<Cliente> grupo = new ArrayList<>(pares);
        grupo.add(cliente);
        List<ClienteAnaliseDTO.Metrica> metricas = List.of(
            metrica("Receita mensal", "moeda", cliente, pares, grupo, receitaDe),
            metrica("Serviços contratados", "numero", cliente, pares, grupo,
                c -> servicos.getOrDefault(c.getId(), Set.of()).size()),
            metrica("Contratos ativos", "numero", cliente, pares, grupo, c -> ativos.getOrDefault(c.getId(), 0)));

        // ---------- mapa de serviços ----------
        // Todos os serviços que aparecem no grupo; para cada um, quantos pares têm e se o cliente tem.
        Set<String> meus = servicos.getOrDefault(id, Set.of());
        Map<String, Integer> nosPares = new HashMap<>();
        for (Cliente p : pares) {
            for (String s : servicos.getOrDefault(p.getId(), Set.of())) {
                nosPares.merge(s, 1, Integer::sum);
            }
        }
        Set<String> todos = new HashSet<>(nosPares.keySet());
        todos.addAll(meus);
        int totalPares = pares.size();
        List<ClienteAnaliseDTO.ServicoNosPares> mapa = todos.stream()
            .map(s -> new ClienteAnaliseDTO.ServicoNosPares(s, nosPares.getOrDefault(s, 0), totalPares, meus.contains(s)))
            // Primeiro o que ele NÃO tem (as oportunidades), do mais comum entre os pares ao menos comum.
            .sorted(Comparator.comparing(ClienteAnaliseDTO.ServicoNosPares::clienteTem)
                .thenComparing(Comparator.comparingInt(ClienteAnaliseDTO.ServicoNosPares::paresComServico).reversed())
                .thenComparing(ClienteAnaliseDTO.ServicoNosPares::nome))
            .limit(MAXIMO_SERVICOS)
            .toList();

        // ---------- evolução: receita do cliente e mediana dos pares, mês a mês ----------
        Map<String, List<SerieDTO.Ponto>> historico = fotografiaService.receitaPorCliente();
        Map<String, Map<String, Double>> paresPorMes = new HashMap<>();
        for (Cliente p : pares) {
            for (SerieDTO.Ponto ponto : historico.getOrDefault(String.valueOf(p.getId()), List.of())) {
                paresPorMes.computeIfAbsent(ponto.mes(), k -> new HashMap<>()).put(String.valueOf(p.getId()), ponto.valor());
            }
        }
        List<ClienteAnaliseDTO.Mes> evolucao = historico.getOrDefault(String.valueOf(id), List.of()).stream()
            .map(p -> new ClienteAnaliseDTO.Mes(p.mes(), p.valor(),
                mediana(new ArrayList<>(paresPorMes.getOrDefault(p.mes(), Map.of()).values())), p.exemplo()))
            .toList();

        return new ClienteAnaliseDTO(resumo, new ClienteAnaliseDTO.Pares(criterio, pares.size(), metricas), mapa, evolucao);
    }

    // Receita anual (mensal × 12) dividida pelo faturamento anual. null quando não há faturamento.
    static Double participacaoNoFaturamento(double receitaMensal, Double faturamento) {
        return faturamento == null || faturamento <= 0 ? null : receitaMensal * 12 / faturamento;
    }

    private static ClienteAnaliseDTO.Metrica metrica(String nome, String unidade, Cliente cliente, List<Cliente> pares,
                                                     List<Cliente> grupo, ToDoubleFunction<Cliente> valorDe) {
        double valor = valorDe.applyAsDouble(cliente);
        double minimo = grupo.stream().mapToDouble(valorDe).min().orElse(valor);
        double maximo = grupo.stream().mapToDouble(valorDe).max().orElse(valor);
        Double mediana = mediana(pares.stream().map(valorDe::applyAsDouble).toList());
        int posicao = 1 + (int) grupo.stream().filter(c -> valorDe.applyAsDouble(c) > valor).count();
        return new ClienteAnaliseDTO.Metrica(nome, unidade, valor, mediana == null ? valor : mediana, minimo, maximo,
                                             posicao, grupo.size());
    }

    // Mediana: o valor do meio da lista ordenada (com tamanho par, a média dos dois do meio).
    // Usamos mediana, e não média, para um cliente gigante não puxar a referência do grupo.
    static Double mediana(List<Double> valores) {
        if (valores.isEmpty()) {
            return null;
        }
        List<Double> ordenados = valores.stream().sorted().toList();
        int meio = ordenados.size() / 2;
        return ordenados.size() % 2 == 1 ? ordenados.get(meio) : (ordenados.get(meio - 1) + ordenados.get(meio)) / 2;
    }
}
