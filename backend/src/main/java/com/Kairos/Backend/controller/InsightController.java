package com.Kairos.Backend.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.dto.InsightDTO;
import com.Kairos.Backend.model.Insights;
import com.Kairos.Backend.service.InsightService;



@RestController 
// Todas as rotas da API ficam em /api/... (é o caminho liberado provisoriamente no SecurityConfig).
@RequestMapping("/api/insights")
public class InsightController {

    private final InsightService service;                  
        public InsightController(InsightService service){
            this.service = service;
        }
    
    @GetMapping("/{id}")                            //buscando id 
    public Insights listarId(@PathVariable int id){ //criando fução para listar o id de acordo com os ids buscados
        return service.buscaIdInsight(id);          //usando função do service para busca de ids
    }
    
    // Antes era @GetMapping("/{}"): "{}" não é um caminho válido. Sem caminho, a lista responde na raiz do controller (GET /api/...).
    @GetMapping                                          //buscando no geral sem path declarado
    public List<InsightDTO> listarinsights(){                    //lista em formato DTO: cada insight vem com id e nome do cliente
        return service.buscaInsights();                         //ultilizando a função do services para encontrar os insights do repositorio
    }
    
    // Antes era @PostMapping("/{id}"): na criação ainda não existe id (o banco gera). O POST vai na raiz do controller.
    @PostMapping                                                            //ultilizando a requisição tipo post para criar um item novo no banco
    public ResponseEntity<Insights> criarInsight(@RequestBody Insights insight){    // criando uma função ultilizando ResponseEntity para ter o retorno HTTP referente a este objeto
        Insights novoInsight = service.saveInsight(insight);                        //colocando a função de criar um insight ultilizando a função do services
        return ResponseEntity.status(201).body(novoInsight);                        // 201 = Created (criado). Antes era 204 = No Content, que significa "sem corpo" e contradiz devolver o novoInsight
    }

    // POST /api/insights/lote -> usado pelo pipeline em Python (data-python/main.py).
    // Recebe a lista inteira de insights calculados e substitui os antigos.
    // Responde { "gravados": N }.
    @PostMapping("/lote")
    public Map<String, Integer> substituirInsights(@RequestBody List<InsightDTO.Novo> novos){
        return Map.of("gravados", service.substituirInsights(novos));
    }

    // POST /api/insights/recalcular -> botão "Recalcular sinais". Roda o pipeline em Python e espera terminar.
    @PostMapping("/recalcular")
    // O token de quem clicou vai junto: o Python usa ele para chamar a API de volta (ver InsightService).
    public Map<String, Object> recalcular(@AuthenticationPrincipal Jwt jwt){
        return service.recalcular(jwt.getTokenValue());
    }
}
