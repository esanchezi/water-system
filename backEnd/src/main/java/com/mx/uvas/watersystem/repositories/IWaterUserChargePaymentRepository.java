package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.WaterUserChargePaymentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface IWaterUserChargePaymentRepository extends JpaRepository<WaterUserChargePaymentEntity, Integer> {

    // Abonos activos a cargos hechos desde los recibos dados -- para mostrar
    // en el listado de recibos a qué cargo se aplicó cada uno.
    @Query("SELECT p FROM WaterUserChargePaymentEntity p JOIN FETCH p.cargo c JOIN FETCH c.concepto LEFT JOIN FETCH p.waterReceiptPayment " +
           "WHERE p.estatus = 1 AND p.waterReceipt.aguaReciboId IN :ids")
    List<WaterUserChargePaymentEntity> findActivosByReciboIds(@Param("ids") Collection<Integer> ids);

    List<WaterUserChargePaymentEntity> findByWaterReceipt_AguaReciboIdAndEstatus(Integer reciboId, Integer estatus);
}
