package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.AvisoGeneralEnteradoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface IAvisoGeneralEnteradoRepository extends JpaRepository<AvisoGeneralEnteradoEntity, Integer> {
    List<AvisoGeneralEnteradoEntity> findByAvisoGeneral_AvisoGeneralId(Integer avisoGeneralId);

    List<AvisoGeneralEnteradoEntity> findByWaterUser_AguaUsuarioId(Integer aguaUsuarioId);

    Optional<AvisoGeneralEnteradoEntity> findByAvisoGeneral_AvisoGeneralIdAndWaterUser_AguaUsuarioId(Integer avisoGeneralId, Integer aguaUsuarioId);

    long countByAvisoGeneral_AvisoGeneralIdAndEstado(Integer avisoGeneralId, String estado);
}
