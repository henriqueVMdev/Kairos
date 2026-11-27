package com.Kairos.Backend.repository;

import java.util.List;

import com.Kairos.Backend.model.Fotografia;

public interface FotografiaRepository extends LeituraRepository<Fotografia, Integer> {
    // Em ordem de data: o service agrupa em séries mensais.
    // ...NotOrderBy: todos os recortes MENOS um (a carteira sem o recorte por cliente).
    List<Fotografia> findByRecorteNotOrderByDataAsc(String recorte);
    // Uma métrica de um recorte (ex.: receita de cada cliente).
    List<Fotografia> findByRecorteAndMetricaOrderByDataAsc(String recorte, String metrica);
}
