package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.WaterUserChargeWaiverEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface IWaterUserChargeWaiverRepository extends JpaRepository<WaterUserChargeWaiverEntity, Integer> {
}
