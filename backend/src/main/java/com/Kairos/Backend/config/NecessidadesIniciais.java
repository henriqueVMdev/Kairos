package com.Kairos.Backend.config;

import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.Kairos.Backend.model.Necessidade;
import com.Kairos.Backend.repository.NecessidadeRepository;

// Referência INICIAL de necessidades de telecom por segmento e porte (base do briefing do cliente).
// Criada uma vez, com a tabela vazia, e marcada como "referência inicial": não é dado da empresa,
// é um ponto de partida que o consultor revisa e ajusta na tela /necessidades.
//
// Os serviços citados são os que aparecem nas planilhas (mesmos nomes da coluna "Serviços contratados").
@Component
@Order(4)
public class NecessidadesIniciais implements CommandLineRunner {

    private static final String P = Necessidade.PEQUENO;
    private static final String M = Necessidade.MEDIO;
    private static final String E = Necessidade.ESSENCIAL;
    private static final String R = Necessidade.RECOMENDADO;
    private static final String TODOS = Necessidade.TODOS;

    // Método (e não uma lista fixa): cada chamada cria objetos NOVOS. Entidade já gravada guarda o id;
    // reaproveitar os mesmos objetos num banco novo (outro teste, por exemplo) faria o JPA achar que já existem.
    static List<Necessidade> referencia() {
        return List.of(
        // ---------- todos os segmentos ----------
        nova("Conectividade principal", TODOS, P, E, "Link dedicado; Internet banda larga",
            "Sem internet o negócio para: vendas, sistemas, pagamentos e atendimento dependem dela.",
            "Quanto tempo a operação aguenta sem internet hoje?"),
        nova("Link de alta disponibilidade", TODOS, M, E, "Link dedicado",
            "Uma empresa desse porte não pode depender de banda larga compartilhada: o link dedicado tem banda garantida e prazo de reparo em contrato.",
            "Já tiveram uma queda de internet que parou o trabalho? Quanto custou?"),
        nova("Segurança da rede", TODOS, P, R, "Firewall gerenciado",
            "Ataques de sequestro de dados (ransomware) atingem empresas de todos os tamanhos; sem firewall, a rede fica exposta.",
            "Quem cuida hoje da segurança da rede e dos acessos?"),
        nova("Segurança da rede (porte médio)", TODOS, M, E, "Firewall gerenciado",
            "Com mais gente, mais sistemas e mais dados, uma invasão para a empresa inteira e pode expor dados de clientes.",
            "Se um computador fosse invadido hoje, o que a empresa perderia?"),
        nova("Comunicação de voz", TODOS, P, R, "Telefonia IP",
            "Telefonia IP reduz o custo das ligações e liga ramais de várias unidades como se fossem um só lugar.",
            "Como os clientes falam com a empresa hoje, e quanto custa a conta de telefone?"),
        // ---------- Indústria ----------
        nova("Backup e continuidade da produção", "Indústria", M, E, "Data center",
            "Sistemas de produção e ERP parados param a fábrica; cópia em data center garante a retomada em horas, não em dias.",
            "Onde ficam os servidores e as cópias de segurança? Já testaram restaurar?"),
        nova("Wi-Fi no chão de fábrica", "Indústria", M, R, "Wi-Fi corporativo",
            "Coletores, tablets e sensores na produção precisam de Wi-Fi estável em toda a área, não só no escritório.",
            "A rede sem fio chega bem em toda a área de produção?"),
        // ---------- Comércio ----------
        nova("Wi-Fi para loja e equipe", "Comércio", P, R, "Wi-Fi corporativo",
            "No varejo, Wi-Fi estável sustenta maquininhas, estoque e atendimento no salão; separado do Wi-Fi dos clientes.",
            "As maquininhas e o caixa usam a mesma rede que os clientes?"),
        nova("Conexão de pagamentos sem queda", "Comércio", M, E, "Link dedicado",
            "Em loja de porte médio, cada minuto sem conexão é venda perdida no caixa.",
            "O que acontece no caixa quando a internet cai?"),
        // ---------- Serviços ----------
        nova("Proteção de dados pessoais (LGPD)", "Serviços", P, E, "Firewall gerenciado",
            "Clínicas, escolas e escritórios guardam dados pessoais; a LGPD exige proteção, e um vazamento gera multa e perda de confiança.",
            "Onde ficam os dados de clientes, pacientes ou alunos, e quem tem acesso?"),
        nova("Backup em nuvem", "Serviços", M, R, "Data center",
            "Prontuários, contratos e cadastros perdidos não voltam; cópia fora da empresa protege contra falha, roubo e ransomware.",
            "Se o servidor quebrasse hoje, de quando seria a última cópia dos dados?"));
    }

    private final NecessidadeRepository repository;

    public NecessidadesIniciais(NecessidadeRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        if (repository.count() == 0) {
            repository.saveAll(referencia());
        }
    }

    private static Necessidade nova(String nome, String segmento, String porte, String importancia, String atendidaPor,
                                    String motivo, String pergunta) {
        return new Necessidade(nome, segmento, porte, importancia, atendidaPor, motivo, pergunta, true);
    }
}
