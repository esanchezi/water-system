package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.FeeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IFeeRepository extends JpaRepository <FeeEntity,Integer>{
    List<FeeEntity> findByEstatus(Integer estatus);

    // Cuotas generadas por el modulo de locales se identifican por su observacion.
    java.util.Optional<FeeEntity> findFirstByObservacionesAndEstatus(String observaciones, Integer estatus);
}
