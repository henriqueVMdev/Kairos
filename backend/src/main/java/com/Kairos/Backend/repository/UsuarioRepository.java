package com.Kairos.Backend.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.Kairos.Backend.model.Usuario;

// O ÚNICO repositório com save() e delete(): usuários são a única tabela que o backend grava.
// (Os outros estendem LeituraRepository; quem grava clientes, contratos e sinais é o Python.)
public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {
    Optional<Usuario> findByEmail(String email);
}
