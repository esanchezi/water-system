package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.AvisoComiteFotoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IAvisoComiteFotoRepository extends JpaRepository<AvisoComiteFotoEntity, Integer> {

    List<AvisoComiteFotoEntity> findByAvisoComite_AvisoComiteIdAndEstatus(Integer avisoComiteId, Integer estatus);
}
