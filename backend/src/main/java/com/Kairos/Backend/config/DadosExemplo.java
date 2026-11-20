package com.Kairos.Backend.config;

import java.time.LocalDate;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.Kairos.Backend.model.Cliente;
import com.Kairos.Backend.model.Consultor;
import com.Kairos.Backend.model.Contrato;
import com.Kairos.Backend.model.Servico;
import com.Kairos.Backend.repository.ClienteRepository;
import com.Kairos.Backend.repository.ConsultorRepository;
import com.Kairos.Backend.repository.ContratoRepository;
import com.Kairos.Backend.repository.ServicoRepository;
import com.Kairos.Backend.service.PainelService;

// Popula o banco com dados de EXEMPLO quando ele está vazio, para o painel ter o que mostrar
// antes de existir uma tela para cadastrar contratos e serviços.
//
// CommandLineRunner: o Spring chama run() uma vez, logo depois que o backend sobe.
// @ConditionalOnProperty: esta classe só existe se kairos.dados-exemplo = true (application.yaml).
//   Para desligar: KAIROS_DADOS_EXEMPLO=false no backend/.env.
//
// Como saber o que é exemplo: todo cliente daqui tem e-mail terminado em "@exemplo.kairos"
// e o nome termina com "(exemplo)". O painel mostra um aviso enquanto eles existirem.
// Para apagar só os exemplos depois:
//   DELETE FROM insights; DELETE FROM servico; DELETE FROM contrato;   (e então)
//   DELETE FROM clientes WHERE email LIKE '%@exemplo.kairos';
//
// Os dados seguem o formato da planilha da empresa (código, consultor, segmento, nível, faixa de
// faturamento, serviços) e foram escolhidos para que cada regra do pipeline em Python encontre um caso.
@Component
@ConditionalOnProperty(name = "kairos.dados-exemplo", havingValue = "true")
@Order(1) // antes do HistoricoExemplo, que parte dos clientes criados aqui
public class DadosExemplo implements CommandLineRunner {

    private final ConsultorRepository consultorRepository;
    private final ClienteRepository clienteRepository;
    private final ContratoRepository contratoRepository;
    private final ServicoRepository servicoRepository;

    public DadosExemplo(ConsultorRepository consultorRepository, ClienteRepository clienteRepository,
                        ContratoRepository contratoRepository, ServicoRepository servicoRepository) {
        this.consultorRepository = consultorRepository;
        this.clienteRepository = clienteRepository;
        this.contratoRepository = contratoRepository;
        this.servicoRepository = servicoRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        // Só popula banco vazio: nunca mistura exemplo com dados reais já enviados.
        if (clienteRepository.count() > 0) {
            return;
        }

        // Três consultores fictícios: a planilha real traz o "consultor responsável" em cada linha.
        Consultor ana = consultor("Ana Ribeiro");
        Consultor bruno = consultor("Bruno Costa");
        Consultor carla = consultor("Carla Mendes");

        LocalDate hoje = LocalDate.now();

        // Mesmo formato da planilha: código, consultor, segmento, nível e FAIXA de faturamento (texto).
        // Os valores foram pensados para cada regra do pipeline (data-python/insights.py) achar um caso.
        Cliente souza     = cliente(ana,   "1001", "Metalúrgica Souza", "Indústria", 'A', "360 mil a 4,8 milhões");
        Cliente bomPreco  = cliente(bruno, "1002", "Mercado Bom Preço", "Comércio", 'B', "360 mil a 4,8 milhões");
        Cliente padaria   = cliente(bruno, "1003", "Padaria Central", "Comércio", 'C', "Até 360 mil");
        Cliente clinica   = cliente(carla, "1004", "Clínica Vida", "Serviços", 'B', "360 mil a 4,8 milhões");
        Cliente horizonte = cliente(ana,   "1005", "Construtora Horizonte", "Indústria", 'A', "Acima de 30 milhões"); // muito acima da indústria
        Cliente prado     = cliente(ana,   "1006", "Usinagem Prado", "Indústria", 'B', "360 mil a 4,8 milhões");
        Cliente fundicao  = cliente(carla, "1007", "Fundição Real", "Indústria", 'C', "4,8 a 30 milhões");     // nível C, faixa alta
        Cliente lima      = cliente(carla, "1008", "Transportes Lima", "Serviços", 'A', "360 mil a 4,8 milhões"); // nível A sem contrato ativo
        Cliente escola    = cliente(bruno, "1009", "Escola Saber", "Serviços", 'C', "Até 360 mil");
        Cliente aco       = cliente(ana,   "1010", "Aço Forte", "Indústria", 'B', "360 mil a 4,8 milhões");

        // Serviços contratados, como viriam na coluna "serviços" da planilha (sem contrato).
        servicosDaPlanilha(souza, "Link dedicado", "Telefonia IP");
        servicosDaPlanilha(bomPreco, "Link dedicado", "Wi-Fi corporativo");
        servicosDaPlanilha(padaria, "Internet banda larga");
        servicosDaPlanilha(clinica, "Link dedicado", "Firewall gerenciado", "Telefonia IP");
        servicosDaPlanilha(horizonte, "Link dedicado", "Firewall gerenciado", "Data center");
        servicosDaPlanilha(prado, "Link dedicado");
        servicosDaPlanilha(fundicao, "Internet banda larga", "Telefonia IP");
        servicosDaPlanilha(lima, "Link dedicado", "Rastreamento de frota");
        servicosDaPlanilha(escola, "Internet banda larga", "Wi-Fi corporativo");
        servicosDaPlanilha(aco, "Link dedicado", "Telefonia IP");

        // Contratos (criados na tela de detalhe; aqui, de exemplo). new Contrato(cliente, valor, status, início)
        Contrato cSouza    = contrato(souza, 12000, Contrato.ATIVO, hoje.minusDays(180));
        contrato(bomPreco, 4800, Contrato.ATIVO, hoje.minusDays(90));
        contrato(padaria, 1500, Contrato.ENCERRADO, hoje.minusDays(400));
        Contrato cClinica  = contrato(clinica, 9000, Contrato.PENDENTE, hoje.minusDays(45));  // pendente há 45 dias
        Contrato cHoriz    = contrato(horizonte, 38000, Contrato.ATIVO, hoje.minusDays(60));
        contrato(horizonte, 15000, Contrato.PENDENTE, hoje.minusDays(10));
        contrato(prado, 16000, Contrato.ATIVO, hoje.minusDays(120));
        contrato(fundicao, 8000, Contrato.ATIVO, hoje.minusDays(200));
        contrato(lima, 6000, Contrato.ENCERRADO, hoje.minusDays(300));
        contrato(escola, 2500, Contrato.PENDENTE, hoje.minusDays(5));
        contrato(aco, 7000, Contrato.ATIVO, hoje.minusDays(150));

        servico("Consultoria", "Projeto de rede", souza, cSouza);
        servico("Instalação", "Cabeamento estruturado", clinica, cClinica);
        servico("Consultoria", "Plano de contingência", horizonte, cHoriz);
    }

    private Consultor consultor(String nome) {
        return consultorRepository.findFirstByNomeIgnoreCase(nome)
            .orElseGet(() -> consultorRepository.save(new Consultor(nome, 0)));
    }

    private Cliente cliente(Consultor consultor, String codigo, String nome, String segmento, char nivel, String faixa) {
        Cliente cliente = new Cliente(0, nome + " (exemplo)", segmento, nivel, null);
        cliente.setCodigo(codigo);
        cliente.setFaixaFaturamento(faixa);
        // "Metalúrgica Souza" -> "metalurgica.souza@exemplo.kairos" (o domínio marca o cliente como exemplo)
        String usuario = java.text.Normalizer.normalize(nome, java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")          // tira os acentos
            .toLowerCase()
            .replace(' ', '.');
        cliente.setEmail(usuario + PainelService.DOMINIO_EXEMPLO);
        cliente.setConsultor(consultor);
        return clienteRepository.save(cliente);
    }

    private void servicosDaPlanilha(Cliente cliente, String... servicos) {
        for (String s : servicos) {
            servicoRepository.save(new Servico(s, s, "", cliente, null));
        }
    }

    private Contrato contrato(Cliente cliente, double valor, int status, LocalDate inicio) {
        return contratoRepository.save(new Contrato(cliente, valor, status, inicio));
    }

    private void servico(String categoria, String nome, Cliente cliente, Contrato contrato) {
        servicoRepository.save(new Servico(categoria, nome, "Serviço de exemplo", cliente, contrato));
    }
}
