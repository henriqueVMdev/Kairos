package com.Kairos.Backend.service;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(InsightService.class);

    // Tempo máximo do pipeline. 120 s: além das regras, ele agora ajusta modelos de previsão (statsmodels).
    static final int TEMPO_LIMITE_SEGUNDOS = 120;

    // Como rodar o pipeline em Python (application.yaml -> kairos.pipeline).
    private final String comandoPipeline;
    private final String pastaPipeline;
    private final boolean automatico;
    private final FotografiaService fotografiaService;

    // Fila de UMA thread para as análises automáticas: roda fora da requisição (o envio da planilha
    // responde na hora) e uma de cada vez (dois envios seguidos não disparam dois Pythons ao mesmo tempo).
    private final ExecutorService fila = Executors.newSingleThreadExecutor();

        public InsightService(InsightsRepository repository, ClienteRepository clienteRepository,
                              ContratoRepository contratoRepository, FotografiaService fotografiaService,
                              @Value("${kairos.pipeline.comando}") String comandoPipeline,
                              @Value("${kairos.pipeline.pasta}") String pastaPipeline,
                              @Value("${kairos.pipeline.automatico}") boolean automatico){
            this.repository = repository;
            this.clienteRepository = clienteRepository;
            this.contratoRepository = contratoRepository;
            this.fotografiaService = fotografiaService;
            this.comandoPipeline = comandoPipeline;
            this.pastaPipeline = pastaPipeline;
            this.automatico = automatico;
        }

    // Chamado depois de cada envio de planilha (ClienteController.enviarPlanilha).
    // Atualiza a fotografia do dia ANTES de rodar o Python, para a análise já ver a carteira nova
    // (o interceptor também atualiza, mas só depois da resposta; aqui não dá para depender dessa ordem).
    // Erros só vão para o log: quem enviou a planilha já recebeu a resposta e não está esperando a análise.
    public void recalcularEmSegundoPlano(String token){
        if (!automatico) {
            return;
        }
        fila.submit(() -> {
            try {
                fotografiaService.registrarHoje();
                Map<String, Object> resultado = recalcular(token);
                log.info("Análise automática depois do envio: {}", resultado);
            } catch (RuntimeException e) {
                log.warn("Análise automática falhou: {}", e.getMessage());
            }
        });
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
            boolean terminou = processo.waitFor(TEMPO_LIMITE_SEGUNDOS, TimeUnit.SECONDS);
            String saida = new String(processo.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (!terminou) {
                processo.destroyForcibly();
                throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "A análise demorou mais de " + TEMPO_LIMITE_SEGUNDOS + " segundos e foi interrompida.");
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
