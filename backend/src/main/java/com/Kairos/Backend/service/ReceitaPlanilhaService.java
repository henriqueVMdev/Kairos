package com.Kairos.Backend.service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.model.Cliente;
import com.Kairos.Backend.model.Contrato;
import com.Kairos.Backend.model.PrecoServico;
import com.Kairos.Backend.model.Servico;
import com.Kairos.Backend.repository.ClienteRepository;
import com.Kairos.Backend.repository.ContratoRepository;
import com.Kairos.Backend.repository.PrecoServicoRepository;
import com.Kairos.Backend.repository.ServicoRepository;

// Receita dos clientes que vieram da planilha.
//
// O problema: a receita do Kairos é a soma dos contratos ativos, mas a planilha da empresa não traz
// contrato nenhum (traz os serviços contratados, sem preço). Sem isto, todo cliente da planilha
// teria receita zero, e painel, previsões, sinais e cenários ficariam vazios.
//
// A solução: um contrato AUTOMÁTICO por cliente, criado e atualizado pelo sistema (Contrato.origem):
//   1. a planilha trouxe "Valor mensal" -> contrato "planilha" com esse valor (dado da empresa, sempre vale);
//   2. senão, e o cliente não tem nenhum contrato cadastrado à mão -> contrato "estimado" com a soma
//      dos preços (tela /precos) dos serviços que a planilha lista para ele;
//   3. senão, nenhum contrato automático: quem tem contrato cadastrado à mão é medido por eles.
// Como tudo (painel, Python, cenários) já lê os contratos, a receita aparece em todo o sistema.
@Service
public class ReceitaPlanilhaService {

    private final ContratoRepository contratoRepository;
    private final ServicoRepository servicoRepository;
    private final PrecoServicoRepository precoRepository;
    private final ClienteRepository clienteRepository;

    public ReceitaPlanilhaService(ContratoRepository contratoRepository, ServicoRepository servicoRepository,
                                  PrecoServicoRepository precoRepository, ClienteRepository clienteRepository) {
        this.contratoRepository = contratoRepository;
        this.servicoRepository = servicoRepository;
        this.precoRepository = precoRepository;
        this.clienteRepository = clienteRepository;
    }

    // Chamado no envio da planilha, cliente por cliente (ClienteService.salvarLote).
    // valorMensal = o que veio na coluna "Valor mensal" (null ou 0 = a planilha não trouxe).
    @Transactional
    public void sincronizar(Cliente cliente, Double valorMensal) {
        Optional<Contrato> automatico = automaticoDe(cliente.getId());
        if (valorMensal != null && valorMensal > 0) {
            Contrato c = automatico.orElseGet(() -> novo(cliente));
            c.setOrigem(Contrato.ORIGEM_PLANILHA);
            c.setValue(valorMensal);
            c.setStatus(Contrato.ATIVO);
            contratoRepository.save(c);
            return;
        }
        // A planilha mais nova não trouxe valor: o valor antigo da planilha não vale mais.
        automatico.filter(c -> Contrato.ORIGEM_PLANILHA.equals(c.getOrigem())).ifPresent(contratoRepository::delete);
        recalcularEstimado(cliente);
    }

    // Refaz o contrato estimado de um cliente (preço mudou, contrato à mão criado ou apagado...).
    // Não mexe em contrato de origem "planilha": esse só muda com uma planilha nova.
    @Transactional
    public void recalcularEstimado(Cliente cliente) {
        List<Contrato> contratos = contratoRepository.findByClienteId(cliente.getId());
        Optional<Contrato> automatico = contratos.stream().filter(Contrato::automatico).findFirst();
        if (automatico.filter(c -> Contrato.ORIGEM_PLANILHA.equals(c.getOrigem())).isPresent()) {
            return;
        }
        boolean temContratoAMao = contratos.stream().anyMatch(c -> !c.automatico());
        double estimado = estimativa(cliente.getId(), precosPorNome());
        if (temContratoAMao || estimado <= 0) {
            automatico.ifPresent(contratoRepository::delete);
            return;
        }
        Contrato c = automatico.orElseGet(() -> novo(cliente));
        c.setOrigem(Contrato.ORIGEM_ESTIMADO);
        c.setValue(estimado);
        c.setStatus(Contrato.ATIVO);
        contratoRepository.save(c);
    }

    // Todos os clientes (preços mudaram, ou o backend acabou de subir).
    @Transactional
    public void recalcularTodos() {
        clienteRepository.findAll().forEach(this::recalcularEstimado);
    }

    // Soma dos preços dos serviços da planilha do cliente (serviço sem preço conta 0).
    private double estimativa(int clienteId, Map<String, Double> precos) {
        return servicoRepository.findByClienteIdAndContratoIsNull(clienteId).stream()
            .mapToDouble(s -> precos.getOrDefault(chave(s.getNome()), 0.0))
            .sum();
    }

    // ---------- tabela de preços (tela /precos) ----------

    // Um serviço na tabela: preço (null = ainda sem preço), se é de exemplo e quantos clientes o contratam.
    public record Preco(String nome, Double valorMensal, boolean exemplo, long clientes) {}

    // O que a tela envia para gravar: só o nome e o preço (null = tirar o preço).
    public record NovoPreco(String nome, Double valorMensal) {}

    // Todos os serviços que aparecem nas planilhas, com ou sem preço, mais os que só têm preço.
    @Transactional(readOnly = true)
    public List<Preco> precos() {
        Map<String, PrecoServico> tabela = new HashMap<>();
        precoRepository.findAll().forEach(p -> tabela.put(chave(p.getNome()), p));
        // nome normalizado -> [nome como aparece, quantos clientes]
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
                return new Preco(e.getValue(), p == null ? null : p.getValorMensal(), p != null && p.isExemplo(),
                                 clientes.getOrDefault(e.getKey(), 0L));
            })
            // Sem preço primeiro (é o que falta preencher), depois os mais usados.
            .sorted(Comparator.comparing((Preco p) -> p.valorMensal() != null)
                .thenComparing(Comparator.comparingLong(Preco::clientes).reversed())
                .thenComparing(Preco::nome))
            .toList();
    }

    // PUT /api/precos: grava os preços enviados e recalcula a receita estimada de toda a carteira.
    // valorMensal null = tirar o preço. Preço editado deixa de ser "de exemplo".
    @Transactional
    public List<Preco> salvarPrecos(List<NovoPreco> novos) {
        if (novos == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie a lista de preços.");
        }
        for (NovoPreco p : novos) {
            if (p.nome() == null || p.nome().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Serviço sem nome.");
            }
            if (p.valorMensal() != null && p.valorMensal() < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O preço de " + p.nome() + " não pode ser negativo.");
            }
            Optional<PrecoServico> atual = precoRepository.findFirstByNomeIgnoreCase(p.nome().trim());
            if (p.valorMensal() == null) {
                atual.ifPresent(precoRepository::delete);
            } else if (atual.isPresent()) {
                if (atual.get().getValorMensal() != p.valorMensal()) {
                    atual.get().setValorMensal(p.valorMensal());
                    atual.get().setExemplo(false);
                }
            } else {
                precoRepository.save(new PrecoServico(p.nome().trim(), p.valorMensal(), false));
            }
        }
        precoRepository.flush();
        recalcularTodos();
        return precos();
    }

    private Map<String, Double> precosPorNome() {
        Map<String, Double> precos = new HashMap<>();
        precoRepository.findAll().forEach(p -> precos.put(chave(p.getNome()), p.getValorMensal()));
        return precos;
    }

    private Optional<Contrato> automaticoDe(int clienteId) {
        return contratoRepository.findByClienteId(clienteId).stream().filter(Contrato::automatico).findFirst();
    }

    // Contrato automático novo: começa na data em que o cliente entrou no Kairos.
    private static Contrato novo(Cliente cliente) {
        return new Contrato(cliente, 0, Contrato.ATIVO,
            cliente.getDataCadastro() == null ? LocalDate.now() : cliente.getDataCadastro());
    }

    // "Link  dedicado " -> "link dedicado": o mesmo serviço escrito de jeitos diferentes.
    static String chave(String nome) {
        return nome == null ? "" : nome.trim().replaceAll("\\s+", " ").toLowerCase();
    }
}
