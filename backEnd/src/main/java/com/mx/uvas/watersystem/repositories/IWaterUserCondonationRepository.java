package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.WaterUserCondonationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface IWaterUserCondonationRepository extends JpaRepository<WaterUserCondonationEntity, Integer> {

    // Historial completo (activas y dadas de baja) de un usuario, para su ficha.
    @Query("SELECT c FROM WaterUserCondonationEntity c JOIN c.waterUser wu " +
            "WHERE wu.noUsuario = :noUser ORDER BY c.anio DESC, c.condonacionId DESC")
    List<WaterUserCondonationEntity> findByNoUser(@Param("noUser") Integer noUser);

    // Solo las activas de un grupo de usuarios, para el cálculo del adeudo.
    @Query("SELECT c FROM WaterUserCondonationEntity c JOIN FETCH c.waterUser wu " +
            "WHERE c.estatus = 1 AND wu.aguaUsuarioId IN :ids")
    List<WaterUserCondonationEntity> findActivasByUsuarios(@Param("ids") Collection<Integer> ids);
}
