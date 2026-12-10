package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.WaterProyectoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IWaterProyectoRepository extends JpaRepository<WaterProyectoEntity, Integer> {
    List<WaterProyectoEntity> findByEstatusOrderByNombreAsc(Integer estatus);
}
