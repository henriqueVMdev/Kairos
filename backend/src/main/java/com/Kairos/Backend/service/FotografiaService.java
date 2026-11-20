package com.Kairos.Backend.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.Kairos.Backend.dto.SerieDTO;
import com.Kairos.Backend.model.Cliente;
import com.Kairos.Backend.model.Contrato;
import com.Kairos.Backend.model.Fotografia;
import com.Kairos.Backend.repository.ClienteRepository;
import com.Kairos.Backend.repository.ContratoRepository;
import com.Kairos.Backend.repository.FotografiaRepository;

// Tira a "fotografia" diária da carteira (ver model/Fotografia) e monta as séries mensais.
//
// Quando a fotografia é tirada:
//   - quando o backend sobe (aoIniciar, logo abaixo);
//   - depois de qualquer alteração em clientes ou contratos (config/FotografiaAutomatica).
// Uma por dia: a do dia é sempre substituída pela mais recente.
@Service
public class FotografiaService {

    // Identifica uma série: recorte + chave + métrica. record = classe só de dados, com equals/hashCode prontos,
    // então serve como chave de Map.
    public record Chave(String recorte, String chave, String metrica) {}

    private final FotografiaRepository repository;
    private final ClienteRepository clienteRepository;
    private final ContratoRepository contratoRepository;
    private final TransactionTemplate transacao;

    public FotografiaService(FotografiaRepository repository, ClienteRepository clienteRepository,
                             ContratoRepository contratoRepository, PlatformTransactionManager transacoes) {
        this.repository = repository;
        this.clienteRepository = clienteRepository;
        this.contratoRepository = contratoRepository;
        this.transacao = new TransactionTemplate(transacoes);
    }

    // ApplicationReadyEvent: o Spring avisa quando o backend terminou de subir (depois dos CommandLineRunner,
    // ou seja, depois dos dados de exemplo). Assim o dia de hoje sempre tem fotografia.
    @EventListener(ApplicationReadyEvent.class)
    public void aoIniciar() {
        registrarHoje();
    }

    // Apaga a fotografia de hoje e grava a nova.
    //
    // synchronized + transação DENTRO do método: duas chamadas ao mesmo tempo (uma alteração na tela
    // e a análise automática em segundo plano, por exemplo) rodam uma depois da outra, e a segunda só
    // começa depois que a primeira GRAVOU (commit). Com @Transactional no método, o commit aconteceria
    // depois de sair do synchronized, e as duas ainda poderiam se atropelar.
    // ponytail: trava só dentro desta instância do backend; com várias instâncias, usar trava no banco.
    public synchronized void registrarHoje() {
        transacao.executeWithoutResult(status -> {
            LocalDate hoje = LocalDate.now();
            repository.apagarDoDia(hoje);
            List<Fotografia> novas = new ArrayList<>();
            calcular(hoje).forEach((k, valor) -> novas.add(new Fotografia(hoje, k.recorte(), k.chave(), k.metrica(), valor, false)));
            repository.saveAll(novas);
        });
    }

    // Os números da carteira num dia, por recorte. Não grava nada: o HistoricoExemplo também usa
    // este cálculo como ponto de partida do histórico de demonstração.
    @Transactional(readOnly = true)
    public Map<Chave, Double> calcular(LocalDate dia) {
        List<Cliente> clientes = clienteRepository.findAll();
        // id do cliente -> contratos dele (uma passada só pelos contratos)
        Map<Integer, List<Contrato>> contratosPorCliente = contratoRepository.findAll().stream()
            .filter(c -> c.getCliente() != null)
            .collect(Collectors.groupingBy(c -> c.getCliente().getId()));

        Map<Chave, Double> valores = new LinkedHashMap<>();
        // Cada recorte = uma função que diz a qual grupo o cliente pertence (null = fica de fora daquele recorte).
        Map<String, Function<Cliente, String>> recortes = new LinkedHashMap<>();
        recortes.put(Fotografia.CARTEIRA, c -> "");
        recortes.put(Fotografia.SEGMENTO, Cliente::getSegmento);
        recortes.put(Fotografia.NIVEL, c -> c.getNivel() == null ? null : String.valueOf(c.getNivel()));
        recortes.put(Fotografia.CONSULTOR, c -> c.getConsultor() == null ? null : c.getConsultor().getNome());

        // Por cliente: só receita e contratos ativos (é o que a ficha do cliente mostra no tempo).
        for (Cliente c : clientes) {
            List<Contrato> ativos = contratosPorCliente.getOrDefault(c.getId(), List.of()).stream()
                .filter(ct -> ct.getStatus() == Contrato.ATIVO).toList();
            String chave = String.valueOf(c.getId());
            valores.put(new Chave(Fotografia.CLIENTE, chave, Fotografia.RECEITA_ATIVA), ativos.stream().mapToDouble(Contrato::getValue).sum());
            valores.put(new Chave(Fotografia.CLIENTE, chave, Fotografia.CONTRATOS_ATIVOS), (double) ativos.size());
        }

        recortes.forEach((recorte, grupoDe) -> {
            Map<String, List<Cliente>> grupos = clientes.stream()
                .filter(c -> grupoDe.apply(c) != null)
                .collect(Collectors.groupingBy(grupoDe, TreeMap::new, Collectors.toList()));
            grupos.forEach((chave, doGrupo) -> {
                List<Contrato> contratos = doGrupo.stream()
                    .flatMap(c -> contratosPorCliente.getOrDefault(c.getId(), List.of()).stream())
                    .toList();
                List<Contrato> ativos = contratos.stream().filter(c -> c.getStatus() == Contrato.ATIVO).toList();
                long clientesAtivos = doGrupo.stream()
                    .filter(c -> contratosPorCliente.getOrDefault(c.getId(), List.of()).stream()
                        .anyMatch(ct -> ct.getStatus() == Contrato.ATIVO))
                    .count();
                YearMonth mes = YearMonth.from(dia);

                valores.put(new Chave(recorte, chave, Fotografia.CLIENTES), (double) doGrupo.size());
                valores.put(new Chave(recorte, chave, Fotografia.CLIENTES_ATIVOS), (double) clientesAtivos);
                valores.put(new Chave(recorte, chave, Fotografia.RECEITA_ATIVA), ativos.stream().mapToDouble(Contrato::getValue).sum());
                valores.put(new Chave(recorte, chave, Fotografia.CONTRATOS_ATIVOS), (double) ativos.size());
                valores.put(new Chave(recorte, chave, Fotografia.CONTRATOS_PENDENTES),
                    (double) contratos.stream().filter(c -> c.getStatus() == Contrato.PENDENTE).count());
                valores.put(new Chave(recorte, chave, Fotografia.CONTRATOS_ENCERRADOS),
                    (double) contratos.stream().filter(c -> c.getStatus() == Contrato.ENCERRADO).count());
                valores.put(new Chave(recorte, chave, Fotografia.NOVOS_CONTRATOS),
                    (double) contratos.stream()
                        .filter(c -> !c.automatico()) // os automáticos da planilha não são vendas novas
                        .filter(c -> c.getDataInicio() != null && YearMonth.from(c.getDataInicio()).equals(mes)
                                     && !c.getDataInicio().isAfter(dia))
                        .count());
            });
        });
        return valores;
    }

    // GET /api/fotografias/mensal: as fotografias viram séries com UM ponto por mês.
    // O ponto do mês é a ÚLTIMA fotografia daquele mês (como a carteira terminou o mês).
    // Se o mês tem fotografia real e de exemplo, vale a real, mesmo que a de exemplo tenha data maior.
    // O mês atual entra com a fotografia mais recente, então ainda está "em andamento".
    @Transactional(readOnly = true)
    public List<SerieDTO> mensal() {
        return agruparPorMes(repository.findByRecorteNotOrderByDataAsc(Fotografia.CLIENTE));
    }

    // Receita mês a mês de CADA cliente: id do cliente -> pontos. Usado na análise da ficha do cliente.
    @Transactional(readOnly = true)
    public Map<String, List<SerieDTO.Ponto>> receitaPorCliente() {
        return agruparPorMes(repository.findByRecorteAndMetricaOrderByDataAsc(Fotografia.CLIENTE, Fotografia.RECEITA_ATIVA))
            .stream()
            .collect(Collectors.toMap(SerieDTO::chave, SerieDTO::pontos));
    }

    private List<SerieDTO> agruparPorMes(List<Fotografia> fotografias) {
        // série -> (mês -> última fotografia do mês). A lista vem em ordem de data, então o put
        // de uma data mais nova sobrescreve a anterior do mesmo mês. TreeMap mantém os meses em ordem.
        Map<Chave, TreeMap<YearMonth, Fotografia>> series = new TreeMap<>(
            Comparator.comparing(Chave::recorte).thenComparing(Chave::chave).thenComparing(Chave::metrica));
        for (Fotografia f : fotografias) {
            TreeMap<YearMonth, Fotografia> meses = series.computeIfAbsent(
                new Chave(f.getRecorte(), f.getChave(), f.getMetrica()), k -> new TreeMap<>());
            Fotografia jaNoMes = meses.get(YearMonth.from(f.getData()));
            if (jaNoMes == null || jaNoMes.isExemplo() || !f.isExemplo()) {
                meses.put(YearMonth.from(f.getData()), f);
            }
        }
        return series.entrySet().stream()
            .map(e -> new SerieDTO(e.getKey().recorte(), e.getKey().chave(), e.getKey().metrica(),
                e.getValue().entrySet().stream()
                    .map(p -> new SerieDTO.Ponto(p.getKey().toString(), p.getValue().getValor(), p.getValue().isExemplo()))
                    .toList()))
            .toList();
    }
}
