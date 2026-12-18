package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.ReglaNivelNegocioEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IReglaNivelNegocioRepository extends JpaRepository<ReglaNivelNegocioEntity, Integer> {
    List<ReglaNivelNegocioEntity> findByEstatus(Integer estatus);
}
