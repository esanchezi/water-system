package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.AvisoGeneralFotoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IAvisoGeneralFotoRepository extends JpaRepository<AvisoGeneralFotoEntity, Integer> {
    List<AvisoGeneralFotoEntity> findByAvisoGeneral_AvisoGeneralIdAndEstatusOrderByHojaNoAscFotoIdAsc(Integer avisoGeneralId, Integer estatus);
}
