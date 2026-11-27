package com.Kairos.Backend.service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.Kairos.Backend.dto.PrecoDTO;
import com.Kairos.Backend.model.PrecoServico;
import com.Kairos.Backend.model.Servico;
import com.Kairos.Backend.repository.PrecoServicoRepository;
import com.Kairos.Backend.repository.ServicoRepository;

// Tabela de preços dos serviços (tela /precos).
//
// Para que serve: a planilha da empresa traz os serviços de cada cliente, mas não o preço. Sem preço,
// cliente sem "Valor mensal" teria receita zero. O Python cria para ele um contrato "estimado" com a soma
// dos preços desta tabela (data-python/carteira.py, recalcular_estimado). Mudou um preço, ele recalcula tudo.
@Service
public class PrecoService {

    private final PrecoServicoRepository precoRepository;
    private final ServicoRepository servicoRepository;
    private final PythonCliente python;

    public PrecoService(PrecoServicoRepository precoRepository, ServicoRepository servicoRepository, PythonCliente python) {
        this.precoRepository = precoRepository;
        this.servicoRepository = servicoRepository;
        this.python = python;
    }

    // Todos os serviços que aparecem nas planilhas, com ou sem preço, mais os que só têm preço.
    @Transactional(readOnly = true)
    public List<PrecoDTO.Linha> precos() {
        Map<String, PrecoServico> tabela = new HashMap<>();
        precoRepository.findAll().forEach(p -> tabela.put(chave(p.getNome()), p));
        // nome normalizado -> nome como aparece; nome normalizado -> quantos clientes
        Map<String, String> nomes = new TreeMap<>();
        Map<String, Long> clientes = new HashMap<>();
        for (Servico s : servicoRepository.findAll()) {
            if (s.getContrato() != null || s.cliente() == null) continue; // só serviços da planilha
            nomes.putIfAbsent(chave(s.getNome()), s.getNome());
            clientes.merge(chave(s.getNome()), 1L, Long::sum);
        }
        tabela.forEach((k, p) -> nomes.putIfAbsent(k, p.getNome()));
        return nomes.entrySet().stream()
            .map(e -> {
                PrecoServico p = tabela.get(e.getKey());
                return new PrecoDTO.Linha(e.getValue(), p == null ? null : p.getValorMensal(), p != null && p.isExemplo(),
                                          clientes.getOrDefault(e.getKey(), 0L));
            })
            // Sem preço primeiro (é o que falta preencher), depois os mais usados.
            .sorted(Comparator.comparing((PrecoDTO.Linha p) -> p.valorMensal() != null)
                .thenComparing(Comparator.comparingLong(PrecoDTO.Linha::clientes).reversed())
                .thenComparing(PrecoDTO.Linha::nome))
            .toList();
    }

    // PUT /api/precos: o Python grava e recalcula a receita estimada; o backend devolve a tabela atualizada.
    public List<PrecoDTO.Linha> salvar(List<PrecoDTO.Novo> novos) {
        python.put("/precos", novos);
        return precos();
    }

    // "Link  dedicado " -> "link dedicado": o mesmo serviço escrito de jeitos diferentes.
    static String chave(String nome) {
        return nome == null ? "" : nome.trim().replaceAll("\\s+", " ").toLowerCase();
    }
}
