package com.Kairos.Backend.service;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.dto.InsightDTO;
import com.Kairos.Backend.model.Insights;
import com.Kairos.Backend.repository.ClienteRepository;
import com.Kairos.Backend.repository.ContratoRepository;
import com.Kairos.Backend.repository.InsightsRepository;

@Service
public class InsightService {

    private final InsightsRepository repository;
    private final ClienteRepository clienteRepository;
    private final ContratoRepository contratoRepository;

    // Como rodar o pipeline em Python (application.yaml -> kairos.pipeline).
    private final String comandoPipeline;
    private final String pastaPipeline;

        public InsightService(InsightsRepository repository, ClienteRepository clienteRepository,
                              ContratoRepository contratoRepository,
                              @Value("${kairos.pipeline.comando}") String comandoPipeline,
                              @Value("${kairos.pipeline.pasta}") String pastaPipeline){
            this.repository = repository;
            this.clienteRepository = clienteRepository;
            this.contratoRepository = contratoRepository;
            this.comandoPipeline = comandoPipeline;
            this.pastaPipeline = pastaPipeline;
        }

    public Insights buscaIdInsight(int id){
        return repository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Insight " + id + " não encontrado."));
    }

    // Lista em formato DTO, do mais recente para o mais antigo.
    // @Transactional(readOnly = true): mantém a conexão aberta enquanto o DTO lê cliente e contrato de cada insight.
    @Transactional(readOnly = true)
    public List<InsightDTO> buscaInsights(){
        return repository.findAllByOrderByDataGeracaoDescIdDesc().stream()
            .map(InsightDTO::de)      // InsightDTO::de = "para cada insight, chame InsightDTO.de(insight)"
            .toList();
    }

    public Insights saveInsight(Insights insight){
        return repository.save(insight);
    }

    // Recebe a lista gerada pelo pipeline em Python e SUBSTITUI os insights antigos.
    // Os insights são calculados a partir dos dados atuais; os de ontem podem já não valer
    // (o contrato pendente pode ter sido ativado). Por isso apaga tudo e grava a lista nova.
    @Transactional
    public int substituirInsights(List<InsightDTO.Novo> novos){
        repository.deleteAll();
        for (InsightDTO.Novo novo : novos) {
            // findById(...).orElse(null): se o Python mandar um id que não existe, o insight fica sem cliente.
            var cliente = novo.clienteId() == null ? null : clienteRepository.findById(novo.clienteId()).orElse(null);
            var contrato = novo.contratoId() == null ? null : contratoRepository.findById(novo.contratoId()).orElse(null);
            repository.save(new Insights(novo.tipo(), novo.descricao(), cliente, contrato));
        }
        return novos.size();
    }

    // POST /api/insights/recalcular: roda o pipeline em Python (data-python/main.py) e espera terminar.
    //
    // ProcessBuilder executa um programa do sistema operacional, como se fosse no terminal.
    // O comando é FIXO (vem do application.yaml); nada do que o usuário digita entra nele.
    // Isso importa: montar comando com texto do usuário abriria a porta para executar qualquer coisa no servidor.
    //
    // Sem @Transactional de propósito: o Python chama a API de volta (POST /api/insights/lote),
    // e essa chamada abre a própria transação.
    //
    // token: o JWT de quem clicou. A API agora exige login, então o Python também precisa de um token.
    // Ele vai pela variável de ambiente KAIROS_TOKEN do processo (data-python/config.py lê),
    // e não como argumento do comando: argumentos aparecem para qualquer um na lista de processos (ps).
    public Map<String, Object> recalcular(String token){
        File pasta = new File(pastaPipeline);
        if (!pasta.isDirectory()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "A análise não está disponível neste servidor (pasta do pipeline não encontrada).");
        }
        try {
            ProcessBuilder comando = new ProcessBuilder(Arrays.asList(comandoPipeline.split(" ")))
                .directory(pasta)
                .redirectErrorStream(true);  // junta a saída de erro com a normal, para ler tudo de uma vez
            comando.environment().put("KAIROS_TOKEN", token);
            Process processo = comando.start();

            // waitFor com tempo limite: se o Python travar, o backend não fica preso para sempre.
            boolean terminou = processo.waitFor(60, TimeUnit.SECONDS);
            String saida = new String(processo.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (!terminou) {
                processo.destroyForcibly();
                throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "A análise demorou mais de 60 segundos e foi interrompida.");
            }
            if (processo.exitValue() != 0) {
                // A última linha da saída do Python costuma ser a mensagem de erro (ver data-python/api.py).
                String[] linhas = saida.split("\\R");
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "A análise falhou: " + linhas[linhas.length - 1]);
            }
            return Map.of("gravados", repository.count());
        } catch (java.io.IOException e) {
            // IOException aqui = o comando nem existe (Python não instalado ou caminho errado).
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "A análise não está disponível neste servidor (Python não encontrado).");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "A análise foi interrompida.");
        }
    }
}
