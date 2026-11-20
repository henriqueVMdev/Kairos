package com.Kairos.Backend.config;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.Kairos.Backend.model.PrecoServico;
import com.Kairos.Backend.repository.PrecoServicoRepository;
import com.Kairos.Backend.service.ReceitaPlanilhaService;

// Ao subir o backend:
//   1. com dados de exemplo ligados e a tabela vazia, cria preços de DEMONSTRAÇÃO (marcados como exemplo)
//      para os serviços que as planilhas de exemplo usam;
//   2. sempre, recalcula a receita estimada da carteira (preços ou clientes podem ter mudado com o backend desligado).
// @Order(2): depois do DadosExemplo (clientes) e antes do HistoricoExemplo, que parte da receita de hoje.
@Component
@Order(2)
public class PrecosIniciais implements CommandLineRunner {

    // Preços mensais de demonstração (R$). Não são preços reais da empresa: ficam marcados como exemplo
    // e o consultor troca na tela /precos.
    static final Map<String, Double> PRECOS_EXEMPLO = Map.ofEntries(
        Map.entry("Link dedicado", 1800.0),
        Map.entry("Internet banda larga", 300.0),
        Map.entry("Telefonia IP", 450.0),
        Map.entry("Wi-Fi corporativo", 350.0),
        Map.entry("Firewall gerenciado", 900.0),
        Map.entry("Data center", 2500.0),
        Map.entry("Rastreamento de frota", 600.0));

    private final PrecoServicoRepository precoRepository;
    private final ReceitaPlanilhaService receitaPlanilha;
    private final boolean dadosExemplo;

    public PrecosIniciais(PrecoServicoRepository precoRepository, ReceitaPlanilhaService receitaPlanilha,
                          @Value("${kairos.dados-exemplo}") boolean dadosExemplo) {
        this.precoRepository = precoRepository;
        this.receitaPlanilha = receitaPlanilha;
        this.dadosExemplo = dadosExemplo;
    }

    @Override
    public void run(String... args) {
        if (dadosExemplo && precoRepository.count() == 0) {
            PRECOS_EXEMPLO.forEach((nome, valor) -> precoRepository.save(new PrecoServico(nome, valor, true)));
        }
        receitaPlanilha.recalcularTodos();
    }
}
