package com.Kairos.Backend.repository;

import java.util.List;

import com.Kairos.Backend.model.Cliente;

// Repository conversa com o banco. Os métodos são "query methods": o Spring monta o SQL a partir do NOME.
//   existsByEmailEndingWith("@x") -> SELECT ... WHERE email LIKE '%@x'
public interface ClienteRepository extends LeituraRepository<Cliente, Integer> {
    // Os clientes de exemplo usam o domínio "@exemplo.kairos"; assim o Painel sabe avisar que há dados de exemplo.
    boolean existsByEmailEndingWith(String sufixo);
    // Todos os clientes de um segmento: usados para comparar o faturamento de um cliente com os vizinhos.
    List<Cliente> findBySegmento(String segmento);
}
