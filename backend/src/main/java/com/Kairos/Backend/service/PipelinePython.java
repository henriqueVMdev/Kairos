package com.Kairos.Backend.service;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

// Executa o pipeline Python (data-python/main.py) e devolve o que ele escreveu na saída.
// Usado pela análise (InsightService.recalcular) e pelo Monte Carlo (CenarioService).
//
// ProcessBuilder executa um programa do sistema operacional, como se fosse no terminal.
// O comando é FIXO (vem do application.yaml); nada do que o usuário digita entra nele.
// Isso importa: montar comando com texto do usuário abriria a porta para executar qualquer coisa no servidor.
// Dados do usuário (as premissas do Monte Carlo) vão pela ENTRADA PADRÃO (stdin), como texto JSON,
// nunca como parte do comando.
@Component
public class PipelinePython {

    // Tempo máximo do pipeline. 120 s: além das regras, ele ajusta modelos de previsão (statsmodels).
    static final int TEMPO_LIMITE_SEGUNDOS = 120;

    private final String comando;
    private final String pasta;

    public PipelinePython(@Value("${kairos.pipeline.comando}") String comando,
                          @Value("${kairos.pipeline.pasta}") String pasta) {
        this.comando = comando;
        this.pasta = pasta;
    }

    // token: o JWT de quem pediu. O Python chama a API de volta com ele (variável KAIROS_TOKEN do processo,
    // e não argumento do comando: argumentos aparecem para qualquer um na lista de processos, "ps").
    // entrada: texto enviado ao stdin do Python (null = nada).
    // argumentos: acrescentados ao comando fixo (ex.: "monte-carlo"). Só valores fixos do código, nunca do usuário.
    public String executar(String token, String entrada, String... argumentos) {
        File diretorio = new File(pasta);
        if (!diretorio.isDirectory()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "A análise não está disponível neste servidor (pasta do pipeline não encontrada).");
        }
        List<String> partes = new ArrayList<>(Arrays.asList(comando.split(" ")));
        partes.addAll(Arrays.asList(argumentos));
        Path arquivoSaida = null;
        try {
            // A saída vai para um arquivo temporário, e não para um "cano" lido no fim: se o Python escrevesse
            // mais do que cabe no cano (~64 KB), ele travaria esperando alguém ler, e o backend esperando ele terminar.
            arquivoSaida = Files.createTempFile("kairos-pipeline", ".txt");
            ProcessBuilder construtor = new ProcessBuilder(partes)
                .directory(diretorio)
                .redirectErrorStream(true)               // erros e saída normal no mesmo arquivo
                .redirectOutput(arquivoSaida.toFile());
            construtor.environment().put("KAIROS_TOKEN", token);
            Process processo = construtor.start();

            // try-with-resources: fecha o stdin no fim, e o Python entende que a entrada acabou.
            try (OutputStream stdin = processo.getOutputStream()) {
                if (entrada != null) {
                    stdin.write(entrada.getBytes(StandardCharsets.UTF_8));
                }
            }

            // waitFor com tempo limite: se o Python travar, o backend não fica preso para sempre.
            boolean terminou = processo.waitFor(TEMPO_LIMITE_SEGUNDOS, TimeUnit.SECONDS);
            if (!terminou) {
                processo.destroyForcibly();
                throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,
                    "A análise demorou mais de " + TEMPO_LIMITE_SEGUNDOS + " segundos e foi interrompida.");
            }
            String saida = Files.readString(arquivoSaida, StandardCharsets.UTF_8).trim();
            if (processo.exitValue() != 0) {
                // A última linha da saída do Python costuma ser a mensagem de erro (ver data-python/api.py).
                String[] linhas = saida.split("\\R");
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "A análise falhou: " + linhas[linhas.length - 1]);
            }
            return saida;
        } catch (IOException e) {
            // IOException aqui = o comando nem existe (Python não instalado ou caminho errado).
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "A análise não está disponível neste servidor (Python não encontrado).");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "A análise foi interrompida.");
        } finally {
            if (arquivoSaida != null) {
                arquivoSaida.toFile().delete();
            }
        }
    }
}
