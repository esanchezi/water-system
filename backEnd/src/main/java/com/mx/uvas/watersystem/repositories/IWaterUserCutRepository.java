package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.WaterUserCutEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface IWaterUserCutRepository extends JpaRepository<WaterUserCutEntity, Integer> {

    @Query("SELECT c FROM WaterUserCutEntity c JOIN c.waterUser wu " +
            "WHERE wu.noUsuario = :noUser ORDER BY c.fechaCorte DESC")
    List<WaterUserCutEntity> findByNoUser(@Param("noUser") Integer noUser);

    @Query("SELECT c FROM WaterUserCutEntity c JOIN FETCH c.waterUser wu " +
            "WHERE c.estatus = 1 AND wu.aguaUsuarioId IN :ids")
    List<WaterUserCutEntity> findActivosByUsuarios(@Param("ids") Collection<Integer> ids);
}
