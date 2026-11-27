package com.Kairos.Backend.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.Repository;

// Repositório SÓ DE LEITURA: a regra de ouro do Kairós escrita no tipo.
//
// O backend só grava a tabela de usuários (UsuarioRepository, que estende JpaRepository).
// Todas as outras tabelas (clientes, contratos, sinais...) são do Python: quem grava é ele.
// Estendendo Repository (e não JpaRepository), estes repositórios simplesmente NÃO TÊM save() nem delete():
// se alguém tentar gravar por aqui, o código nem compila.
//
// @NoRepositoryBean: o Spring não cria um repositório para esta interface; ela é só a base das outras.
@NoRepositoryBean
public interface LeituraRepository<T, ID> extends Repository<T, ID> {
    List<T> findAll();
    Optional<T> findById(ID id);
    boolean existsById(ID id);
    long count();
}
