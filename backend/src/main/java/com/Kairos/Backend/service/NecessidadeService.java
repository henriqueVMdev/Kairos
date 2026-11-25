package com.Kairos.Backend.service;

import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.Kairos.Backend.model.Necessidade;
import com.Kairos.Backend.repository.NecessidadeRepository;

// Base de referência de necessidades (tela /necessidades). Ver model/Necessidade.
@Service
public class NecessidadeService {

    static final Set<String> PORTES = Set.of(Necessidade.PEQUENO, Necessidade.MEDIO, Necessidade.GRANDE);
    static final Set<String> IMPORTANCIAS = Set.of(Necessidade.ESSENCIAL, Necessidade.RECOMENDADO);

    // O que a tela envia para criar ou editar.
    public record Dados(String nome, String segmento, String porteMinimo, String importancia, String atendidaPor,
                        String motivo, String pergunta) {}

    private final NecessidadeRepository repository;

    public NecessidadeService(NecessidadeRepository repository) {
        this.repository = repository;
    }

    public List<Necessidade> listar() {
        return repository.findAllByOrderBySegmentoAscIdAsc();
    }

    @Transactional
    public Necessidade criar(Dados d) {
        validar(d);
        return repository.save(new Necessidade(d.nome().trim(), d.segmento().trim(), d.porteMinimo(), d.importancia(),
            d.atendidaPor().trim(), d.motivo().trim(), d.pergunta().trim(), false));
    }

    // Editar uma necessidade faz ela deixar de ser "referência inicial": agora é da empresa.
    @Transactional
    public Necessidade atualizar(int id, Dados d) {
        validar(d);
        Necessidade n = repository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Necessidade " + id + " não encontrada."));
        n.setNome(d.nome().trim());
        n.setSegmento(d.segmento().trim());
        n.setPorteMinimo(d.porteMinimo());
        n.setImportancia(d.importancia());
        n.setAtendidaPor(d.atendidaPor().trim());
        n.setMotivo(d.motivo().trim());
        n.setPergunta(d.pergunta().trim());
        n.setReferenciaInicial(false);
        return n;
    }

    @Transactional
    public void excluir(int id) {
        repository.deleteById(id);
    }

    private static void validar(Dados d) {
        if (d == null || vazio(d.nome()) || vazio(d.segmento()) || vazio(d.atendidaPor()) || vazio(d.motivo()) || vazio(d.pergunta())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Preencha nome, segmento, serviços, motivo e pergunta.");
        }
        if (!PORTES.contains(d.porteMinimo())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Porte inválido: use pequeno, medio ou grande.");
        }
        if (!IMPORTANCIAS.contains(d.importancia())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Importância inválida: use essencial ou recomendado.");
        }
        if (d.motivo().length() > 500 || d.pergunta().length() > 300) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Motivo até 500 caracteres e pergunta até 300.");
        }
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }
}
