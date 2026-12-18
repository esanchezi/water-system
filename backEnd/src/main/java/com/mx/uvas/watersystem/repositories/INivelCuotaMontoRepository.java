package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.NivelCuotaMontoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface INivelCuotaMontoRepository extends JpaRepository<NivelCuotaMontoEntity, Integer> {
    List<NivelCuotaMontoEntity> findByEstatusOrderByVigenciaDescOrdenAsc(Integer estatus);
}
