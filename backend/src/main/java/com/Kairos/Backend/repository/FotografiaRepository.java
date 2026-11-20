package com.Kairos.Backend.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.Kairos.Backend.model.Fotografia;

public interface FotografiaRepository extends JpaRepository<Fotografia, Integer> {

    // A fotografia do dia é substituída inteira: apaga a do dia e grava a nova.
    // Um DELETE só no banco (@Modifying + @Query), em vez do deleteBy... do Spring, que carrega
    // cada linha e apaga uma por uma (e reclama se outra requisição apagou a linha antes).
    @Modifying
    @Query("delete from Fotografia f where f.data = :data")
    int apagarDoDia(LocalDate data);

    // Em ordem de data: o service agrupa em séries mensais.
    // ...NotOrderBy: todos os recortes MENOS um (a carteira sem o recorte por cliente).
    List<Fotografia> findByRecorteNotOrderByDataAsc(String recorte);
    // Uma métrica de um recorte (ex.: receita de cada cliente).
    List<Fotografia> findByRecorteAndMetricaOrderByDataAsc(String recorte, String metrica);

    // O histórico de demonstração já chega até esta data, inclusive no recorte por cliente? (HistoricoExemplo)
    boolean existsByExemploTrueAndDataAndRecorte(LocalDate data, String recorte);

    // Apaga o histórico de demonstração (para refazê-lo).
    void deleteByExemploTrue();

    // Apaga histórico de demonstração por cliente de quem NÃO é cliente de exemplo
    // (demonstração só pode existir para os clientes de exemplo; ver HistoricoExemplo).
    @Modifying
    @Query("delete from Fotografia f where f.exemplo = true and f.recorte = :recorte and f.chave not in :chaves")
    int apagarExemploDeOutros(String recorte, java.util.Collection<String> chaves);
}
