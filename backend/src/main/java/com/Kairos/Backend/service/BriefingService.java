package com.Kairos.Backend.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.Kairos.Backend.dto.BriefingDTO;
import com.Kairos.Backend.dto.ClienteAnaliseDTO;
import com.Kairos.Backend.model.Atendimento;
import com.Kairos.Backend.model.Cliente;
import com.Kairos.Backend.model.Contrato;
import com.Kairos.Backend.model.Necessidade;
import com.Kairos.Backend.model.Servico;
import com.Kairos.Backend.repository.AtendimentoRepository;
import com.Kairos.Backend.repository.ContratoRepository;
import com.Kairos.Backend.repository.NecessidadeRepository;
import com.Kairos.Backend.repository.ServicoRepository;
import com.Kairos.Backend.util.Formatos;

// Briefing do atendimento: ajuda o consultor a entender o NEGÓCIO do cliente e a preparar a conversa.
//
//   1. Perfil: porte legal pelo faturamento, faturamento mensal, segmento, tempo de casa, serviços.
//   2. Necessidades: da referência (tela /necessidades), as que valem para o segmento e o porte dele,
//      marcando o que ele já tem e o que falta. O que falta e é essencial é RISCO para a operação dele.
//   3. Roteiro: até 5 pontos para a próxima conversa, do mais urgente ao menos urgente.
// Nada é gravado aqui: é uma leitura dos dados de agora.
@Service
public class BriefingService {

    // Porte pelo faturamento anual. Micro e pequena: Lei Complementar 123/2006 (Simples Nacional).
    // Média e grande: classificação de porte do BNDES.
    static final double LIMITE_MICRO = 360_000;
    static final double LIMITE_EPP = 4_800_000;
    static final double LIMITE_MEDIA = 300_000_000;

    static final int DIAS_PENDENTE = 30;        // contrato pendente há mais que isso: destravar
    static final double QUEDA_RELEVANTE = -0.10; // gasto caiu 10% ou mais em 3 meses: entender
    static final double PARES_OFERTA = 0.5;      // metade ou mais dos pares contratam: oferecer
    static final int MAXIMO_PONTOS = 5;

    private static final List<String> ORDEM_PORTE = List.of(Necessidade.PEQUENO, Necessidade.MEDIO, Necessidade.GRANDE);

    private final ClienteService clienteService;
    private final ClienteAnaliseService analiseService;
    private final NecessidadeRepository necessidadeRepository;
    private final ServicoRepository servicoRepository;
    private final ContratoRepository contratoRepository;
    private final AtendimentoRepository atendimentoRepository;

    public BriefingService(ClienteService clienteService, ClienteAnaliseService analiseService,
                           NecessidadeRepository necessidadeRepository, ServicoRepository servicoRepository,
                           ContratoRepository contratoRepository, AtendimentoRepository atendimentoRepository) {
        this.clienteService = clienteService;
        this.analiseService = analiseService;
        this.necessidadeRepository = necessidadeRepository;
        this.servicoRepository = servicoRepository;
        this.contratoRepository = contratoRepository;
        this.atendimentoRepository = atendimentoRepository;
    }

    @Transactional(readOnly = true)
    public BriefingDTO montar(int id) {
        Cliente cliente = clienteService.buscaClienteId(id); // 404 se não existir
        ClienteAnaliseDTO analise = analiseService.analisar(id);

        // Serviços do cliente (da planilha e dos contratos), sem repetir.
        Set<String> servicos = new LinkedHashSet<>();
        for (Servico s : servicoRepository.findAll()) {
            if (s.cliente() != null && s.cliente().getId() == id) servicos.add(s.getNome().trim());
        }

        BriefingDTO.Perfil perfil = perfil(cliente, new ArrayList<>(servicos));
        String nivelPorte = nivelDoPorte(perfil.porte());

        // ---------- necessidades ----------
        Map<String, ClienteAnaliseDTO.ServicoNosPares> nosPares = new HashMap<>();
        analise.servicos().forEach(s -> nosPares.put(ReceitaPlanilhaService.chave(s.nome()), s));
        Set<String> meus = new LinkedHashSet<>();
        servicos.forEach(s -> meus.add(ReceitaPlanilhaService.chave(s)));

        List<BriefingDTO.Necessidade> necessidades = aplicaveis(cliente.getSegmento(), nivelPorte).stream()
            .map(n -> {
                List<String> atendidaPor = Arrays.stream(n.getAtendidaPor().split(";")).map(String::trim)
                    .filter(s -> !s.isEmpty()).toList();
                String doCliente = servicos.stream()
                    .filter(s -> atendidaPor.stream().anyMatch(a -> ReceitaPlanilhaService.chave(a).equals(ReceitaPlanilhaService.chave(s))))
                    .findFirst().orElse(null);
                // Quantos pares têm algum dos serviços que atendem (o maior entre eles: "pelo menos k").
                Integer comServico = null;
                int totalPares = analise.pares().quantidade();
                for (String a : atendidaPor) {
                    var p = nosPares.get(ReceitaPlanilhaService.chave(a));
                    int k = p == null ? 0 : p.paresComServico();
                    comServico = comServico == null ? k : Math.max(comServico, k);
                }
                return new BriefingDTO.Necessidade(n.getId(), n.getNome(), n.getImportancia(), doCliente != null, doCliente,
                    atendidaPor, n.getMotivo(), n.getPergunta(), totalPares == 0 ? null : comServico,
                    totalPares == 0 ? null : totalPares, n.isReferenciaInicial());
            })
            // Primeiro o que falta e é essencial (risco), depois o que falta, depois o que já tem.
            .sorted(Comparator.comparing(BriefingDTO.Necessidade::atendida)
                .thenComparing(n -> !Necessidade.ESSENCIAL.equals(n.importancia())))
            .toList();
        int essenciais = (int) necessidades.stream().filter(n -> Necessidade.ESSENCIAL.equals(n.importancia())).count();
        int faltando = (int) necessidades.stream().filter(n -> Necessidade.ESSENCIAL.equals(n.importancia()) && !n.atendida()).count();

        return new BriefingDTO(perfil, necessidades, faltando, essenciais, roteiro(id, analise, necessidades, meus));
    }

    // ---------- perfil ----------

    private BriefingDTO.Perfil perfil(Cliente c, List<String> servicos) {
        Double anual = c.valorComparavel();
        String porte = porte(anual);
        LocalDate desde = c.getDataCadastro();
        int meses = desde == null ? 0 : (int) ChronoUnit.MONTHS.between(desde.withDayOfMonth(1), LocalDate.now().withDayOfMonth(1));
        String consultor = c.getConsultor() == null ? null : c.getConsultor().getNome();
        String nivel = c.getNivel() == null ? null : String.valueOf(c.getNivel());

        StringBuilder frase = new StringBuilder(porteNome(porte) == null ? "Empresa" : porteNome(porte).replaceAll(" \\(.*\\)", ""));
        frase.append(" de ").append(c.getSegmento().toLowerCase());
        if (anual != null) {
            frase.append(c.getFaturamento() == null ? ", faturando por volta de " : ", faturando ")
                 .append(Formatos.moedaCurta(anual / 12)).append(" por mês");
        }
        frase.append(". Cliente").append(nivel == null ? "" : " nível " + nivel)
             .append(meses <= 0 ? " desde este mês" : " há " + meses + (meses == 1 ? " mês" : " meses"));
        if (consultor != null) frase.append(", atendido por ").append(consultor);
        frase.append(". ").append(servicos.isEmpty() ? "Ainda não contrata nenhum serviço registrado."
            : "Contrata " + String.join(", ", servicos) + ".");

        return new BriefingDTO.Perfil(porte, porteNome(porte), anual, c.getFaturamento() == null,
            anual == null ? null : anual / 12, c.getSegmento(), nivel, consultor, desde, Math.max(0, meses), servicos,
            frase.toString());
    }

    static String porte(Double faturamentoAnual) {
        if (faturamentoAnual == null) return null;
        if (faturamentoAnual <= LIMITE_MICRO) return "micro";
        if (faturamentoAnual <= LIMITE_EPP) return "epp";
        if (faturamentoAnual <= LIMITE_MEDIA) return "media";
        return "grande";
    }

    static String porteNome(String porte) {
        if (porte == null) return null;
        return switch (porte) {
            case "micro" -> "Microempresa (ME)";
            case "epp" -> "Empresa de pequeno porte (EPP)";
            case "media" -> "Média empresa";
            default -> "Grande empresa";
        };
    }

    // Porte do cliente -> faixa da referência de necessidades. Sem faturamento: o menor (o básico vale para todos).
    static String nivelDoPorte(String porte) {
        if ("media".equals(porte)) return Necessidade.MEDIO;
        if ("grande".equals(porte)) return Necessidade.GRANDE;
        return Necessidade.PEQUENO;
    }

    // Necessidades que valem para o segmento e o porte. Se duas são atendidas pelos mesmos serviços,
    // fica a mais específica (a do segmento ganha da geral; a de porte maior ganha da de porte menor).
    private List<Necessidade> aplicaveis(String segmento, String nivelPorte) {
        int rankCliente = ORDEM_PORTE.indexOf(nivelPorte);
        Map<String, Necessidade> porServicos = new LinkedHashMap<>();
        for (Necessidade n : necessidadeRepository.findAllByOrderBySegmentoAscIdAsc()) {
            boolean doSegmento = Necessidade.TODOS.equals(n.getSegmento())
                || ReceitaPlanilhaService.chave(n.getSegmento()).equals(ReceitaPlanilhaService.chave(segmento));
            if (!doSegmento || ORDEM_PORTE.indexOf(n.getPorteMinimo()) > rankCliente) continue;
            String chave = ReceitaPlanilhaService.chave(n.getAtendidaPor());
            Necessidade atual = porServicos.get(chave);
            if (atual == null || especificidade(n) > especificidade(atual)) porServicos.put(chave, n);
        }
        return new ArrayList<>(porServicos.values());
    }

    private static int especificidade(Necessidade n) {
        return (Necessidade.TODOS.equals(n.getSegmento()) ? 0 : 10) + ORDEM_PORTE.indexOf(n.getPorteMinimo());
    }

    // ---------- roteiro da conversa ----------

    private List<BriefingDTO.Ponto> roteiro(int id, ClienteAnaliseDTO analise, List<BriefingDTO.Necessidade> necessidades,
                                            Set<String> meus) {
        List<BriefingDTO.Ponto> pontos = new ArrayList<>();

        // 1. O que ficou combinado na última conversa e ainda não foi feito.
        Optional<Atendimento> combinado = atendimentoRepository.findByClienteIdOrderByDataDescIdDesc(id).stream()
            .filter(a -> a.getProximoPasso() != null && !a.getProximoPasso().isBlank() && !a.isRetornoFeito())
            .findFirst();
        combinado.ifPresent(a -> pontos.add(new BriefingDTO.Ponto("retomar", "Retomar o combinado", a.getProximoPasso(),
            "Combinado no atendimento de " + Formatos.data(a.getData()) + ".")));

        // 2. Riscos: necessidades essenciais que faltam (as duas primeiras).
        necessidades.stream()
            .filter(n -> !n.atendida() && Necessidade.ESSENCIAL.equals(n.importancia()))
            .limit(2)
            .forEach(n -> pontos.add(new BriefingDTO.Ponto("risco", n.nome(), n.pergunta(),
                n.motivo() + " Solução: " + String.join(" ou ", n.atendidaPor()) + ".")));

        // 3. Contrato parado.
        contratoRepository.findByClienteId(id).stream()
            .filter(c -> !c.automatico() && c.getStatus() == Contrato.PENDENTE && c.getDataInicio() != null)
            .filter(c -> ChronoUnit.DAYS.between(c.getDataInicio(), LocalDate.now()) > DIAS_PENDENTE)
            .findFirst()
            .ifPresent(c -> pontos.add(new BriefingDTO.Ponto("destravar", "Destravar o contrato pendente",
                "Perguntar o que falta para fechar o contrato de " + Formatos.moeda(c.getValue()) + ".",
                "Parado há " + ChronoUnit.DAYS.between(c.getDataInicio(), LocalDate.now())
                    + " dias: o projeto do cliente pode ter esfriado ou mudado.")));

        // 4. Queda no gasto (sinal de que algo mudou no negócio dele).
        var evolucao = analise.evolucao();
        if (evolucao.size() >= 4 && evolucao.get(evolucao.size() - 4).receita() > 0) {
            double variacao = evolucao.get(evolucao.size() - 1).receita() / evolucao.get(evolucao.size() - 4).receita() - 1;
            if (variacao <= QUEDA_RELEVANTE) {
                pontos.add(new BriefingDTO.Ponto("entender", "Entender a queda no gasto",
                    "Perguntar se mudou algo na operação: unidades, equipe, fornecedor ou momento do negócio.",
                    "O que ele paga caiu " + Math.round(-variacao * 100) + "% em 3 meses."));
            }
        }

        // 5. O que as empresas parecidas usam e ele não (fora o que já entrou como risco).
        Set<String> jaCitados = new LinkedHashSet<>();
        necessidades.stream().filter(n -> !n.atendida()).forEach(n -> n.atendidaPor().forEach(s -> jaCitados.add(ReceitaPlanilhaService.chave(s))));
        analise.servicos().stream()
            .filter(s -> !s.clienteTem() && s.totalPares() > 0 && (double) s.paresComServico() / s.totalPares() >= PARES_OFERTA)
            .filter(s -> !jaCitados.contains(ReceitaPlanilhaService.chave(s.nome())) && !meus.contains(ReceitaPlanilhaService.chave(s.nome())))
            .findFirst()
            .ifPresent(s -> pontos.add(new BriefingDTO.Ponto("oferecer", "Apresentar " + s.nome(),
                "Mostrar como " + s.nome() + " funciona em empresas parecidas com a dele.",
                s.paresComServico() + " de " + s.totalPares() + " empresas parecidas (" + analise.pares().criterio() + ") já usam.")));

        // 6. Recomendação que falta.
        necessidades.stream()
            .filter(n -> !n.atendida() && !Necessidade.ESSENCIAL.equals(n.importancia()))
            .findFirst()
            .ifPresent(n -> pontos.add(new BriefingDTO.Ponto("sugerir", n.nome(), n.pergunta(), n.motivo())));

        if (pontos.isEmpty()) {
            pontos.add(new BriefingDTO.Ponto("manter", "Cliente com o essencial coberto",
                "Perguntar sobre planos de crescimento e como está o serviço atual.",
                "Bom momento para ouvir, renovar e antecipar a próxima necessidade."));
        }
        return pontos.size() > MAXIMO_PONTOS ? pontos.subList(0, MAXIMO_PONTOS) : pontos;
    }
}
