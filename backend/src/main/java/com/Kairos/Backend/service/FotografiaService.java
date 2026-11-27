package com.Kairos.Backend.service;

import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.Kairos.Backend.dto.SerieDTO;
import com.Kairos.Backend.model.Fotografia;
import com.Kairos.Backend.repository.FotografiaRepository;

// Lê as "fotografias" diárias da carteira (ver model/Fotografia) e monta as séries mensais dos gráficos.
// Quem TIRA a fotografia é o Python (data-python/fotografia.py), na subida e depois de cada alteração.
@Service
public class FotografiaService {

    // Identifica uma série: recorte + chave + métrica. record = classe só de dados, com equals/hashCode prontos,
    // então serve como chave de Map.
    public record Chave(String recorte, String chave, String metrica) {}

    private final FotografiaRepository repository;

    public FotografiaService(FotografiaRepository repository) {
        this.repository = repository;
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
