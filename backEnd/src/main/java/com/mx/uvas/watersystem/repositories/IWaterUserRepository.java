package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.dto.AguaUsuarioSearchDTO;
import com.mx.uvas.watersystem.dto.WaterUserBasicDto;
import com.mx.uvas.watersystem.dto.WaterUserDetailsDto;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface IWaterUserRepository extends JpaRepository<WaterUserEntity,Integer>{

    @Query("SELECT wu " +
            "FROM WaterUserEntity wu " +
            "WHERE wu.estatus = 1 AND wu.noUsuario =:noUser  " +
            "ORDER BY wu.noUsuario")
    WaterUserEntity findByNoUsuario(Integer noUser);

    // Último número de usuario "normal" (los 10000 en adelante son especiales
    // y no cuentan para el consecutivo).
    // Cuantos usuarios vigentes usan cada cuota (apertura de ano: que cuotas se ocupan).
    @Query("SELECT wu.fee.cuotaId, COUNT(wu) FROM WaterUserEntity wu " +
            "WHERE wu.estatus = 1 AND wu.fee IS NOT NULL GROUP BY wu.fee.cuotaId")
    List<Object[]> contarUsuariosPorCuota();

    @Query("SELECT MAX(wu.noUsuario) FROM WaterUserEntity wu WHERE wu.noUsuario < 10000")
    Integer findMaxNoUsuarioRegular();

    @Query("SELECT MAX(wu.noUsuario) FROM WaterUserEntity wu WHERE wu.noUsuario >= 10000")
    Integer findMaxNoUsuarioCorte();

    @Query("SELECT wu " +
            "FROM WaterUserEntity wu " +
            "JOIN  wu.person p " +
            "WHERE wu.estatus = 1 AND p.personaId =:personaId " +
            "ORDER BY p.nombre")
    List<WaterUserEntity> findByPersonaId(Integer personaId);

    @Query("SELECT new com.mx.uvas.watersystem.dto.WaterUserBasicDto(" +
            "wu.noUsuario,wu.aguaUsuarioId, p.personaId,a.direccionId,h.casaId, " +
            "p.nombre, COALESCE(p.nombre2, ''), p.app, COALESCE(p.apm, ''), COALESCE(wu.alias, ''), " +
            "CONCAT(a.calle, ' #', a.numero),h.nombre, " +
            "cc.catalogoOpcionesId, h.casaNo, cc.nombre, a.calle, a.numero, sec.catalogoOpcionesId, COALESCE(h.lado, '')) " +
            "FROM  WaterUserEntity wu " +
            "JOIN  wu.person p " +
            "JOIN  wu.address a " +
            "LEFT JOIN a.catSeccion sec " +
            "LEFT JOIN wu.waterHouse h " +
            "LEFT JOIN h.catCalle cc " +
            "WHERE wu.estatus = 1 " +
            "ORDER BY COALESCE(cc.nombre, a.calle) ASC NULLS LAST, h.casaNo ASC NULLS LAST, a.numero ASC NULLS LAST")
    List<WaterUserBasicDto> getListUsers();

    @Query("SELECT new com.mx.uvas.watersystem.dto.WaterUserDetailsDto(" +
            "wu.aguaUsuarioId, wu.noUsuario, wu.alias, wu.habitaDomicilio, wu.tieneToma, wu.inmuebleRenta, wu.inmuebleSinHabitar, wu.fee.cuotaId, " +
            "wu.frecuenciaPago.catalogoOpcionesId, wu.estatusPago.catalogoOpcionesId,wu.estatusComite.catalogoOpcionesId," +
            "wu.estatusToma.catalogoOpcionesId," +
            "p.personaId, p.nombre, COALESCE(p.nombre2,''), p.app, COALESCE(p.apm,''), " +
            "a.direccionId,a.catSeccion.catalogoOpcionesId, a.calle, a.numero, a.referencia, a.entrecalle1, a.entrecalle2, a.catSeccion.nombre, " +
            "h.nombre,h.casaId, wu.esNegocio, gn.catalogoOpcionesId, gn.nombre, wu.tieneLocal, wu.localEnDomicilio, wu.localRentadoPorUsuario, " +
            "tu.catalogoOpcionesId, tu.nombre, wu.esTiendaAbarrotes, wu.negocioAtendidoPorUsuario, wu.negocioGrande) " +
            "FROM WaterUserEntity wu " +
            "JOIN wu.person p " +
            "JOIN wu.address a " +
            "LEFT JOIN wu.waterHouse h " +
            "LEFT JOIN wu.giroNegocio gn " +
            "LEFT JOIN wu.tipoUsuario tu " +
            "WHERE wu.aguaUsuarioId = :aguaUsuarioId")
    WaterUserDetailsDto getUserDetails(@Param("aguaUsuarioId") Integer aguaUsuarioId);

    List<WaterUserEntity> findAllByOrderByNoUsuario();

    List<WaterUserEntity> findByWaterHouse_CasaIdAndEstatus(Integer casaId, Integer estatus);

    @Query("SELECT wu " +
            "FROM WaterUserEntity wu " +
            "JOIN  wu.person p " +
            "WHERE wu.estatus = 1 AND (p.nombre LIKE %:noUser% or p.nombre2 LIKE %:noUser% or p.app LIKE %:noUser% or p.apm LIKE %:noUser% or wu.alias LIKE %:noUser%) " +
            "ORDER BY p.nombre")
    List<WaterUserEntity> findByNombre(String noUser);

    @Query("SELECT wu " +
            "FROM WaterUserEntity wu " +
            "JOIN  wu.address a " +
            "WHERE wu.estatus = 1 AND a.calle LIKE %:calle%  ")
    List<WaterUserEntity> findByStreet(String calle);

    @Query("SELECT wu " +
            "FROM WaterUserEntity wu " +
            "JOIN  wu.person p " +
            "WHERE wu.estatus = 1 AND (p.nombre LIKE %:name% or p.nombre2 LIKE %:name% ) and (p.app LIKE %:app% or p.apm LIKE %:app%) " +
            "ORDER BY p.nombre")
    List<WaterUserEntity> findByNombreApp(String name, String app);


    // Usuarios activos con su casa (y calle de la casa) precargadas, para
    // reportes que recorren todos los usuarios sin caer en N+1 queries.
    @Query("SELECT wu FROM WaterUserEntity wu " +
            "LEFT JOIN FETCH wu.waterHouse h " +
            "LEFT JOIN FETCH h.catCalle " +
            "WHERE wu.estatus = 1")
    List<WaterUserEntity> findAllActiveWithHouse();

    // Usuarios activos marcados como negocio, con su giro precargado --
    // para el resumen de "cuántos negocios se tienen" en el módulo de censo.
    @Query("SELECT wu FROM WaterUserEntity wu " +
            "LEFT JOIN FETCH wu.giroNegocio " +
            "WHERE wu.estatus = 1 AND wu.esNegocio = true")
    List<WaterUserEntity> findAllNegociosActivos();

    // Búsqueda rápida (autocompletado) por N° de usuario, nombre/apellidos
    // o alias -- hay usuarios que se ubican más fácil por su alias que por
    // su nombre completo, por eso se incluye aquí también.
    @Query(value = """
        SELECT
            au.agua_usuario_id AS aguaUsuarioId,
            au.no_usuario AS noUsuario,
            CONCAT(
                p.nombre,' ',
                COALESCE(p.nombre2,''),' ',
                COALESCE(p.app,''),' ',
                COALESCE(p.apm,''),
                CASE WHEN au.alias IS NOT NULL AND au.alias <> '' THEN CONCAT(' (', au.alias, ')') ELSE '' END
            ) AS nombreCompleto,
            CASE WHEN ac.casa_no IS NULL THEN ''
                 WHEN ac.lado IS NOT NULL AND ac.lado <> '' THEN CONCAT(ac.casa_no, '-', ac.lado)
                 ELSE CAST(ac.casa_no AS CHAR) END AS casaTexto,
            COALESCE(cc.nombre, d.calle, '') AS calle
        FROM agua_usuario au
        INNER JOIN persona p ON p.persona_id = au.persona_id
        LEFT JOIN agua_casa ac ON ac.casa_id = au.casa_id
        LEFT JOIN catalogo_opciones cc ON cc.catalogo_opciones_id = ac.calle_id
        LEFT JOIN direccion d ON d.direccion_id = au.direccion_id
        WHERE au.estatus = 1
        AND (
            au.no_usuario LIKE %:term%
            OR p.nombre LIKE %:term%
            OR p.nombre2 LIKE %:term%
            OR p.app LIKE %:term%
            OR p.apm LIKE %:term%
            OR au.alias LIKE %:term%
            OR CONCAT_WS(' ', p.nombre, p.nombre2, p.app, p.apm) LIKE %:term%
        )
        ORDER BY
            CASE WHEN CAST(au.no_usuario AS CHAR) = :term THEN 0
                 WHEN CONCAT_WS(' ', p.nombre, p.nombre2, p.app, p.apm) LIKE CONCAT(:term, '%') THEN 1
                 ELSE 2 END,
            au.no_usuario
        LIMIT 40
    """, nativeQuery = true)
    List<AguaUsuarioSearchDTO> searchByNoUsuario(@Param("term") String term);

}
