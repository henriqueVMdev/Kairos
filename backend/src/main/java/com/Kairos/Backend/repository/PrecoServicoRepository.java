package com.Kairos.Backend.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.Kairos.Backend.model.PrecoServico;

public interface PrecoServicoRepository extends JpaRepository<PrecoServico, Integer> {

    // O nome vem da planilha: "link dedicado" e "Link dedicado" são o mesmo serviço.
    Optional<PrecoServico> findFirstByNomeIgnoreCase(String nome);
}
