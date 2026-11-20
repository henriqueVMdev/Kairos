package com.Kairos.Backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.Kairos.Backend.dto.ClienteAnaliseDTO;
import com.Kairos.Backend.dto.ClienteDetalheDTO;
import com.Kairos.Backend.dto.ContratoDTO;
import com.Kairos.Backend.dto.FormulariosDTO;
import com.Kairos.Backend.dto.LoteClientesDTO;
import com.Kairos.Backend.dto.PainelDTO;
import com.Kairos.Backend.model.Cliente;
import com.Kairos.Backend.service.ClienteAnaliseService;
import com.Kairos.Backend.service.ClienteService;
import com.Kairos.Backend.service.ContratoService;
import com.Kairos.Backend.service.InsightService;
import com.Kairos.Backend.service.PainelService;

@RestController
// Todas as rotas da API ficam em /api/... (exigem login; regras de acesso no SecurityConfig).
@RequestMapping("/api/clientes")        //controller e quem e recebe as requisições HTTP (JSON, URL, Verbo) repassa para o service

public class ClienteController {
    
    private final ClienteService service;                       //Controler nao tem acesso ao banco entao aqui conecta ao service para comunicar com o banco
    private final PainelService painelService;
    private final ContratoService contratoService;
    private final InsightService insightService;
    private final ClienteAnaliseService analiseService;

        public ClienteController(ClienteService service, PainelService painelService, ContratoService contratoService,
                                 InsightService insightService, ClienteAnaliseService analiseService){
            this.service = service;
            this.painelService = painelService;
            this.contratoService = contratoService;
            this.insightService = insightService;
            this.analiseService = analiseService;
        }
    @GetMapping ("/{id}")
    public Cliente buscarId(@PathVariable int id) {
        return service.buscaClienteId(id);
    }

    // Antes era @GetMapping("/{}"): "{}" não é um caminho válido. Sem caminho, a lista responde na raiz do controller (GET /api/...).
    @GetMapping
    public List<Cliente> buscarClientes(){
        return service.listarCliente();
    }
    // Antes era @PostMapping("/{id}"): na criação ainda não existe id (o banco gera). O POST vai na raiz do controller.
    @PostMapping
    public ResponseEntity<Cliente> criarCliente(@RequestBody Cliente cliente){
        Cliente novoCliente = service.salvarCliente(cliente);
        return ResponseEntity.status(201).body(novoCliente);
    }

    // POST /api/clientes/lote -> o botão "Enviar ao Kairos" da tela /upload.
    // Recebe { nomeArquivo, clientes: [...] } e responde { criados, atualizados }.
    @PostMapping("/lote")
    // @AuthenticationPrincipal Jwt: o Spring entrega o token já conferido de quem fez a requisição.
    // jwt.getSubject() = o claim "sub" = e-mail do usuário logado (UsuarioService.gerarToken).
    public LoteClientesDTO.Resultado enviarPlanilha(@RequestBody LoteClientesDTO lote, @AuthenticationPrincipal Jwt jwt){
        LoteClientesDTO.Resultado resultado = service.salvarLote(lote, jwt.getSubject());
        // Carteira nova = análise nova: sinais e previsões são recalculados em segundo plano.
        insightService.recalcularEmSegundoPlano(jwt.getTokenValue());
        return resultado;
    }

    // GET /api/clientes/resumo -> lista da tela /clientes (todos, com contratos ativos e sinais).
    // Atenção à ordem: "/resumo" é um caminho fixo, e "/{id}" aceita qualquer coisa.
    // O Spring prefere o caminho fixo, então /resumo não é confundido com um id.
    @GetMapping("/resumo")
    public List<PainelDTO.ClienteResumo> resumo(){
        return painelService.resumosClientes();
    }

    // GET /api/clientes/{id}/detalhe -> tela /clientes/:id
    // GET /api/clientes/{id}/analise -> o negócio do cliente: resumo, pares, mapa de serviços e evolução.
    @GetMapping("/{id}/analise")
    public ClienteAnaliseDTO analise(@PathVariable int id){
        return analiseService.analisar(id);
    }

    @GetMapping("/{id}/detalhe")
    public ClienteDetalheDTO detalhe(@PathVariable int id){
        return service.detalhe(id);
    }

    // PUT /api/clientes/{id} -> salva o formulário "Editar cliente".
    // 204 No Content: deu certo e não há corpo na resposta (o frontend recarrega o detalhe).
    @PutMapping("/{id}")
    public ResponseEntity<Void> editar(@PathVariable int id, @RequestBody FormulariosDTO.EdicaoCliente dados){
        service.editar(id, dados);
        return ResponseEntity.noContent().build();
    }

    // POST /api/clientes/{id}/contratos -> "Novo contrato" na tela de detalhe.
    @PostMapping("/{id}/contratos")
    public ResponseEntity<ContratoDTO> novoContrato(@PathVariable int id, @RequestBody FormulariosDTO.NovoContrato dados){
        return ResponseEntity.status(201).body(contratoService.criarParaCliente(id, dados));
    }

    // DELETE /api/clientes/{id} -> 204 No Content (apagou, não há o que devolver).
    // Só CONSULTOR: o SecurityConfig exige SCOPE_CONSULTOR para tudo que não é GET.
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable int id){
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
