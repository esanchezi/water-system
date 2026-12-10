package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.AvisoGeneralEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IAvisoGeneralRepository extends JpaRepository<AvisoGeneralEntity, Integer> {
    List<AvisoGeneralEntity> findByEstatusOrderByFechaEmisionDescAvisoGeneralIdDesc(Integer estatus);
}
