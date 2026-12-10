package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.WaterEgresoUsuarioEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface IWaterEgresoUsuarioRepository extends JpaRepository<WaterEgresoUsuarioEntity, Integer> {

    List<WaterEgresoUsuarioEntity> findByEgreso_AguaEgresosIdAndEstatus(Integer egresoId, Integer estatus);

    List<WaterEgresoUsuarioEntity> findByEgreso_AguaEgresosIdInAndEstatus(List<Integer> egresoIds, Integer estatus);

    // Todas las relaciones activas con egreso y usuario ya cargados (reporte).
    @Query("SELECT r FROM WaterEgresoUsuarioEntity r " +
            "JOIN FETCH r.egreso e " +
            "JOIN FETCH r.usuario u " +
            "WHERE r.estatus = 1 AND e.estatus = 1")
    List<WaterEgresoUsuarioEntity> findAllActivas();
}
