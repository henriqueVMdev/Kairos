package com.Kairos.Backend.repository;

import java.util.List;

import com.Kairos.Backend.model.Telemetria;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TelemetriaRepository extends JpaRepository<Telemetria, Integer>{

    // findTop5 + OrderByIdDesc -> os 5 envios mais recentes (id maior = criado por último).
    List<Telemetria> findTop5ByOrderByIdDesc();
}
