package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.AvisoAdeudoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface IAvisoAdeudoRepository extends JpaRepository<AvisoAdeudoEntity, Integer> {

    // Para asignar el siguiente folio consecutivo -- ver AvisoAdeudoService.
    // NULL si todavía no hay ningún aviso generado (primer folio = 1).
    @Query("SELECT MAX(a.folioNotificacion) FROM AvisoAdeudoEntity a")
    Integer findMaxFolio();

    List<AvisoAdeudoEntity> findByEstatusOrderByFolioNotificacionDesc(Integer estatus);

    List<AvisoAdeudoEntity> findByWaterUser_AguaUsuarioIdAndEstatusOrderByFolioNotificacionDesc(Integer aguaUsuarioId, Integer estatus);

    // "Activas" = no canceladas (estatus ya no marca la cancelación; los
    // registros viejos sin estado_carta cuentan como activas).
    @Query("SELECT a FROM AvisoAdeudoEntity a WHERE a.waterUser.aguaUsuarioId = :aguaUsuarioId "
            + "AND a.estatus = 1 AND (a.estadoCarta IS NULL OR a.estadoCarta <> com.mx.uvas.watersystem.utils.enums.EstadoCarta.CANCELADA) "
            + "ORDER BY a.folioNotificacion DESC")
    List<AvisoAdeudoEntity> findNoCanceladasPorUsuario(@Param("aguaUsuarioId") Integer aguaUsuarioId);

    @Query("SELECT a FROM AvisoAdeudoEntity a WHERE a.waterUser.aguaUsuarioId IN :ids "
            + "AND a.estatus = 1 AND (a.estadoCarta IS NULL OR a.estadoCarta <> com.mx.uvas.watersystem.utils.enums.EstadoCarta.CANCELADA) "
            + "ORDER BY a.folioNotificacion DESC")
    List<AvisoAdeudoEntity> findNoCanceladasDeUsuarios(@Param("ids") List<Integer> ids);

    // ¿Ya hay una carta ligada a este convenio formal?
    boolean existsByAguaConvenioId(Integer aguaConvenioId);

    // Historial completo (activas + canceladas) de un usuario específico --
    // para el acordeón "Cartas generadas" en su ficha. Ver
    // AvisoAdeudoService.porUsuario().
    List<AvisoAdeudoEntity> findByWaterUser_AguaUsuarioIdAndEstatusInOrderByFolioNotificacionDesc(Integer aguaUsuarioId, List<Integer> estatuses);

    // Para el control de Primer/Segundo aviso en la pantalla de candidatos:
    // trae TODOS los avisos activos de un grupo de usuarios, ordenados por
    // folio (consecutivo global) descendente -- como folioNotificacion es
    // el mismo consecutivo para todos, el primer registro de cada usuario
    // en esta lista ya es su aviso más reciente, sin necesidad de agrupar.
    List<AvisoAdeudoEntity> findByWaterUser_AguaUsuarioIdInAndEstatusOrderByFolioNotificacionDesc(
            List<Integer> aguaUsuarioIds, Integer estatus);

    // Historial completo (activas + canceladas) -- el frontend oculta las
    // canceladas por default y las muestra solo si se filtra explícito por
    // ellas (mismo patrón que los usuarios dados de baja en candidatos).
    List<AvisoAdeudoEntity> findByEstatusInOrderByFolioNotificacionDesc(List<Integer> estatuses);

    // v11 (sept. 2026, pedido explícito de Ely -- "mientras no sea pagado el
    // recibo no dejes de mostrar el archivo... el convenio es como un
    // estatus pendiente, no que ya no se le dé seguimiento"): igual que
    // findPendientesDeAtencionPorUsuario, pero SIN filtrar por
    // fechaAtencion -- trae TODAS las entregadas (marcadas atendidas o no),
    // porque ahora lo que decide si de verdad ya no hace falta cobrarla es
    // el saldo del cargo "Aviso" vinculado (ver
    // AvisoAdeudoService.pendientesDeAtencion()), no el checkbox/resultado
    // que se haya capturado en "marcarAtendida".
    @Query("SELECT a FROM AvisoAdeudoEntity a WHERE a.waterUser.aguaUsuarioId = :aguaUsuarioId "
            + "AND a.estatus = 1 AND (a.estadoCarta IS NULL OR a.estadoCarta <> com.mx.uvas.watersystem.utils.enums.EstadoCarta.CANCELADA) AND a.fechaEntrega IS NOT NULL "
            + "AND NOT (a.tipoAviso = 'PRIMERO' AND EXISTS ("
            + "  SELECT 1 FROM AvisoAdeudoEntity b WHERE b.waterUser.aguaUsuarioId = a.waterUser.aguaUsuarioId "
            + "  AND b.tipoAviso = 'SEGUNDO' AND b.estatus = 1 AND (b.estadoCarta IS NULL OR b.estadoCarta <> com.mx.uvas.watersystem.utils.enums.EstadoCarta.CANCELADA) AND b.folioNotificacion > a.folioNotificacion"
            + ")) "
            + "ORDER BY a.fechaEntrega DESC")
    List<AvisoAdeudoEntity> findEntregadasPorUsuario(@Param("aguaUsuarioId") Integer aguaUsuarioId);

    // Búsqueda de una carta por su folio (el folio se repite entre tipos de carta).
    List<AvisoAdeudoEntity> findByFolioNotificacion(Integer folioNotificacion);
}
