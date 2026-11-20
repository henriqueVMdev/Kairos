package com.Kairos.Backend.config;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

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

// Histórico de DEMONSTRAÇÃO: 24 meses de fotografias inventadas, para os gráficos de linha e as
// previsões terem o que mostrar enquanto o histórico real (uma fotografia por dia) ainda é curto.
//
// Só roda com kairos.dados-exemplo = true, só se os clientes de exemplo existem e só uma vez.
// Toda linha gravada aqui tem exemplo = true: as telas e o pipeline sabem que não é dado real.
//
// Como os números são inventados (de trás para frente, a partir da carteira de hoje):
//   - tendência: a carteira cresce ~2% ao mês, então N meses atrás ela valia hoje / 1,02^N;
//   - sazonalidade: dezembro e janeiro são mais fracos (festas e férias);
//   - ruído: ±3% aleatório, para a curva não ficar artificialmente lisa;
//   - um segmento caiu ~5% ao mês nos últimos 4 meses, para o sinal de tendência ter o que achar.
//     É o SEGUNDO segmento em receita hoje (segmentoEmQueda): a carteira total continua crescendo,
//     e a queda aparece num segmento que tem receita de verdade (queda sobre zero continuaria zero).
// Random com semente fixa (42): a mesma "invenção" sempre que o banco é recriado.
@Component
@ConditionalOnProperty(name = "kairos.dados-exemplo", havingValue = "true")
@Order(2) // depois do DadosExemplo (@Order(1)): precisa dos clientes de exemplo já gravados
public class HistoricoExemplo implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(HistoricoExemplo.class);

    static final int MESES = 24;
    static final double CRESCIMENTO_MENSAL = 0.02;
    static final int MESES_DE_QUEDA = 4;
    static final double QUEDA_MENSAL = 0.05;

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
        if (repository.existsByExemploTrue() || !clienteRepository.existsByEmailEndingWith(PainelService.DOMINIO_EXEMPLO)) {
            return;
        }
        Random aleatorio = new Random(42);
        YearMonth atual = YearMonth.now();
        Map<FotografiaService.Chave, Double> hoje = fotografiaService.calcular(LocalDate.now());
        String emQueda = segmentoEmQueda(hoje);

        List<Fotografia> historico = new ArrayList<>();
        for (int m = 1; m <= MESES; m++) {
            YearMonth mes = atual.minusMonths(m);
            // Sazonalidade relativa ao mês atual: se hoje é dezembro (fraco), os meses normais eram mais fortes.
            double sazonal = sazonalidade(mes) / sazonalidade(atual);
            for (var e : hoje.entrySet()) {
                FotografiaService.Chave k = e.getKey();
                double base = e.getValue();
                double valor;
                if (k.metrica().equals(Fotografia.NOVOS_CONTRATOS)) {
                    // Novos contratos não "crescem" como estoque: oscilam em torno de 1/6 dos contratos ativos.
                    double ativos = hoje.getOrDefault(new FotografiaService.Chave(k.recorte(), k.chave(), Fotografia.CONTRATOS_ATIVOS), 0.0);
                    valor = Math.max(ativos / 6, k.recorte().equals(Fotografia.CARTEIRA) ? 1 : 0) * sazonal * ruido(aleatorio);
                } else {
                    valor = base * tendencia(k, m, emQueda) * sazonal * ruido(aleatorio);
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
    static double tendencia(FotografiaService.Chave k, int m, String segmentoEmQueda) {
        boolean emQueda = k.recorte().equals(Fotografia.SEGMENTO) && k.chave().equals(segmentoEmQueda);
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
