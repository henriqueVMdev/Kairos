package com.Kairos.Backend.config;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.Kairos.Backend.model.Fotografia;
import com.Kairos.Backend.repository.ClienteRepository;
import com.Kairos.Backend.repository.FotografiaRepository;
import com.Kairos.Backend.service.FotografiaService;
import com.Kairos.Backend.service.PainelService;

// Histórico de DEMONSTRAÇÃO: 27 meses de fotografias inventadas, para os gráficos de linha e as
// previsões terem o que mostrar enquanto o histórico real (uma fotografia por dia) ainda é curto.
//
// Só roda com kairos.dados-exemplo = true e se os clientes de exemplo existem. Se o histórico já existe
// mas não chega até MESES atrás (foi criado em outro mês, ou com outro tamanho), ele é refeito.
// Toda linha gravada aqui tem exemplo = true: as telas e o pipeline sabem que não é dado real.
//
// Como os números são inventados (de trás para frente, a partir da carteira de hoje):
//   - tendência: a carteira cresce ~2% ao mês, então N meses atrás ela valia hoje / 1,02^N;
//   - sazonalidade: dezembro e janeiro são mais fracos (festas e férias);
//   - ruído: ±3% aleatório, para a curva não ficar artificialmente lisa;
//   - um segmento caiu ~10% ao mês nos últimos 4 meses, para o sinal de tendência ter o que achar
//     (o sinal compara os últimos 3 meses com os 3 anteriores e só aparece a partir de 20% de diferença);
//     É o SEGUNDO segmento em receita hoje (segmentoEmQueda): a carteira total continua crescendo,
//     e a queda aparece num segmento que tem receita de verdade (queda sobre zero continuaria zero).
// Random com semente fixa (42): a mesma "invenção" sempre que o banco é recriado.
@Component
@ConditionalOnProperty(name = "kairos.dados-exemplo", havingValue = "true")
@Order(3) // depois do DadosExemplo (1) e do PrecosIniciais (2): parte da receita de hoje, já com a estimada
public class HistoricoExemplo implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(HistoricoExemplo.class);

    // 27 = 24 meses para treinar o Holt-Winters (ele exige 2 ciclos de 12 meses) + 3 meses para o
    // teste que compara os métodos de previsão (data-python/previsao.py).
    static final int MESES = 27;
    static final double CRESCIMENTO_MENSAL = 0.02;
    static final int MESES_DE_QUEDA = 4;
    static final double QUEDA_MENSAL = 0.10;

    private final FotografiaRepository repository;
    private final ClienteRepository clienteRepository;
    private final FotografiaService fotografiaService;

    public HistoricoExemplo(FotografiaRepository repository, ClienteRepository clienteRepository,
                            FotografiaService fotografiaService) {
        this.repository = repository;
        this.clienteRepository = clienteRepository;
        this.fotografiaService = fotografiaService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        YearMonth atual = YearMonth.now();
        if (!clienteRepository.existsByEmailEndingWith(PainelService.DOMINIO_EXEMPLO)) {
            return;
        }
        // Histórico POR CLIENTE de demonstração só para os clientes de exemplo. Um cliente real (vindo da
        // planilha) começa o histórico no dia em que entrou; inventar meses para ele seria apresentar
        // dado falso como se fosse dele. Também limpa o que versões antigas tenham gravado assim.
        Set<String> clientesExemplo = clienteRepository.findAll().stream()
            .filter(PainelService::ehExemplo)
            .map(c -> String.valueOf(c.getId()))
            .collect(Collectors.toSet());
        repository.apagarExemploDeOutros(Fotografia.CLIENTE, clientesExemplo);
        if (repository.existsByExemploTrueAndDataAndRecorte(atual.minusMonths(MESES).atEndOfMonth(), Fotografia.CLIENTE)) {
            return; // já está completo (chega até MESES atrás e já tem o recorte por cliente)
        }
        repository.deleteByExemploTrue();
        repository.flush(); // apaga antes de gravar (mesmo motivo do FotografiaService.registrarHoje)
        Random aleatorio = new Random(42);
        Map<FotografiaService.Chave, Double> hoje = fotografiaService.calcular(LocalDate.now());
        String emQueda = segmentoEmQueda(hoje);
        // Cliente -> segmento: os clientes do segmento em queda também caem no histórico deles.
        Map<String, String> segmentoDoCliente = new java.util.HashMap<>();
        clienteRepository.findAll().forEach(c -> segmentoDoCliente.put(String.valueOf(c.getId()), c.getSegmento()));

        List<Fotografia> historico = new ArrayList<>();
        for (int m = 1; m <= MESES; m++) {
            YearMonth mes = atual.minusMonths(m);
            // Sazonalidade relativa ao mês atual: se hoje é dezembro (fraco), os meses normais eram mais fortes.
            double sazonal = sazonalidade(mes) / sazonalidade(atual);
            for (var e : hoje.entrySet()) {
                FotografiaService.Chave k = e.getKey();
                if (k.recorte().equals(Fotografia.CLIENTE) && !clientesExemplo.contains(k.chave())) {
                    continue; // cliente real: sem histórico inventado
                }
                double base = e.getValue();
                double valor;
                if (k.metrica().equals(Fotografia.NOVOS_CONTRATOS)) {
                    // Novos contratos são uma CONTAGEM de eventos do mês: oscilam bem mais que um estoque.
                    // Média em torno de 1/3 dos contratos ativos (acompanhando o crescimento da carteira),
                    // e variação de ±√média, como em contagens do tipo "quantos chegaram no mês" (Poisson).
                    double ativos = hoje.getOrDefault(new FotografiaService.Chave(k.recorte(), k.chave(), Fotografia.CONTRATOS_ATIVOS), 0.0);
                    double media = Math.max(ativos / 3, k.recorte().equals(Fotografia.CARTEIRA) ? 1 : 0) * tendencia(k, m, emQueda, segmentoDoCliente) * sazonal;
                    valor = media + aleatorio.nextGaussian() * Math.sqrt(media);
                } else {
                    valor = base * tendencia(k, m, emQueda, segmentoDoCliente) * sazonal * ruido(aleatorio);
                }
                // Contagens são inteiras; dinheiro fica com centavos arredondados.
                boolean contagem = !k.metrica().equals(Fotografia.RECEITA_ATIVA);
                valor = contagem ? Math.max(0, Math.round(valor)) : Math.max(0, Math.round(valor * 100) / 100.0);
                historico.add(new Fotografia(mes.atEndOfMonth(), k.recorte(), k.chave(), k.metrica(), valor, true));
            }
        }
        repository.saveAll(historico);
        log.info("Histórico de demonstração criado: {} meses, {} fotografias (exemplo), segmento em queda: {}.",
            MESES, historico.size(), emQueda);
    }

    // O segundo segmento com mais receita ativa hoje (ou o único, se só houver um).
    static String segmentoEmQueda(Map<FotografiaService.Chave, Double> hoje) {
        List<String> porReceita = hoje.entrySet().stream()
            .filter(e -> e.getKey().recorte().equals(Fotografia.SEGMENTO) && e.getKey().metrica().equals(Fotografia.RECEITA_ATIVA))
            .sorted(Map.Entry.<FotografiaService.Chave, Double>comparingByValue().reversed())
            .map(e -> e.getKey().chave())
            .toList();
        return porReceita.isEmpty() ? null : porReceita.get(Math.min(1, porReceita.size() - 1));
    }

    // Quanto a série valia m meses atrás, em relação a hoje (1.0 = igual a hoje).
    static double tendencia(FotografiaService.Chave k, int m, String segmentoEmQueda, Map<String, String> segmentoDoCliente) {
        boolean emQueda = (k.recorte().equals(Fotografia.SEGMENTO) && k.chave().equals(segmentoEmQueda))
            || (k.recorte().equals(Fotografia.CLIENTE) && segmentoEmQueda != null
                && segmentoEmQueda.equals(segmentoDoCliente.get(k.chave())));
        if (!emQueda) {
            return Math.pow(1 + CRESCIMENTO_MENSAL, -m);
        }
        // Caiu nos últimos meses: antes da queda era MAIOR que hoje; antes disso, crescia como o resto.
        int mesesQueda = Math.min(m, MESES_DE_QUEDA);
        double pico = Math.pow(1 - QUEDA_MENSAL, -mesesQueda);
        return pico * Math.pow(1 + CRESCIMENTO_MENSAL, -(m - mesesQueda));
    }

    static double sazonalidade(YearMonth mes) {
        return switch (mes.getMonthValue()) {
            case 12 -> 0.94;
            case 1 -> 0.95;
            default -> 1.0;
        };
    }

    // nextGaussian = sorteio na curva normal (média 0, desvio 1). × 0,03 = desvio de 3%.
    private static double ruido(Random aleatorio) {
        return 1 + aleatorio.nextGaussian() * 0.03;
    }
}
