package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.WaterHouseFotoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IWaterHouseFotoRepository extends JpaRepository<WaterHouseFotoEntity, Integer> {

    List<WaterHouseFotoEntity> findByWaterHouse_CasaIdAndEstatusOrderByFechaFotoDescFotoIdDesc(Integer casaId, Integer estatus);

    List<WaterHouseFotoEntity> findByEstatus(Integer estatus);
}
