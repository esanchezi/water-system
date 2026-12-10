package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.WaterPuntoReferenciaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IWaterPuntoReferenciaRepository extends JpaRepository<WaterPuntoReferenciaEntity, Integer> {
    List<WaterPuntoReferenciaEntity> findByEstatusOrderByNombreAsc(Integer estatus);
}
