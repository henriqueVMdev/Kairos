package com.Kairos.Backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.dto.PainelDTO;
import com.Kairos.Backend.model.Telemetria;
import com.Kairos.Backend.service.TelemetriaService;

// O RequestBody certo é o do Spring (lê o JSON do corpo). O do Swagger só documenta, não lê nada.
import org.springframework.web.bind.annotation.RequestBody;

@RestController 
// Todas as rotas da API ficam em /api/... (é o caminho liberado provisoriamente no SecurityConfig).
@RequestMapping("/api/telemetria")
public class TelemetriaController {
    
    private final TelemetriaService service;
        public TelemetriaController(TelemetriaService service){
            this.service = service;
        }

    @GetMapping("/{id}")
    public Telemetria listarId(@PathVariable int id){
        return service.buscaIdTelemetria(id);
    }

    // Antes era @GetMapping("/{}"): "{}" não é um caminho válido. Sem caminho, a lista responde na raiz do controller (GET /api/...).
    // GET /api/telemetria -> histórico de envios da tela /upload, mais recente primeiro.
    // Antes devolvia a entidade Telemetria direto, sem ordem e sem dizer quem enviou.
    @GetMapping
    public List<PainelDTO.Envio> listarTelemetria(){
        return service.historico();
    }

    // Antes era @PostMapping("/{id}"): na criação ainda não existe id (o banco gera). O POST vai na raiz do controller.
    @PostMapping
    public ResponseEntity<Telemetria> criarTelemetria(@RequestBody Telemetria telemetria){
        Telemetria novaTelemetria = service.saveTelemetria(telemetria);
        // 201 = Created. Antes era 204 (No Content = resposta sem corpo), que não combina com devolver o objeto criado.
        return ResponseEntity.status(201).body(novaTelemetria);
    }
}
