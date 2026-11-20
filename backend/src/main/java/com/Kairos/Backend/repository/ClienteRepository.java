package com.Kairos.Backend.repository;

import java.util.Optional;

import com.Kairos.Backend.model.Cliente;

import org.springframework.data.jpa.repository.JpaRepository;

//repository conversa como banco de dados

// faz a busca no banco vem por padrao do pring com findAll() findById(id) save(cliente) deleteById(id)

public interface ClienteRepository extends JpaRepository<Cliente, Integer>{

    // O Spring monta a consulta SQL a partir do NOME do método (chamado "query method"):
    // findBy + Email + IgnoreCase  ->  SELECT * FROM clientes WHERE LOWER(email) = LOWER(?)
    // Usado no envio da planilha: se o e-mail já existe, o cliente é atualizado em vez de duplicado.
    Optional<Cliente> findByEmailIgnoreCase(String email);

    // O código interno é a chave do envio da planilha (upsert por código).
    Optional<Cliente> findByCodigo(String codigo);

    // existsBy + Email + EndingWith  ->  existe algum cliente cujo e-mail termina com o texto?
    // Os clientes de exemplo usam o domínio "@exemplo.kairos"; assim o Painel sabe avisar que há dados de exemplo.
    boolean existsByEmailEndingWith(String sufixo);

    // Todos os clientes de um segmento: usados para comparar o faturamento de um cliente com os vizinhos.
    java.util.List<Cliente> findBySegmento(String segmento);
}
