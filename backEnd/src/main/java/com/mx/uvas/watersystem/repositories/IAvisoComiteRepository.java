package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.AvisoComiteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface IAvisoComiteRepository extends JpaRepository<AvisoComiteEntity, Integer> {

    // Para asignar el siguiente folio consecutivo -- secuencia propia,
    // independiente de la de los demás avisos.
    @Query("SELECT MAX(a.folioNotificacion) FROM AvisoComiteEntity a")
    Integer findMaxFolio();

    // Historial completo (activos + cancelados) -- el frontend oculta los
    // cancelados por default, mismo patrón que el resto de avisos.
    List<AvisoComiteEntity> findByEstatusInOrderByFolioNotificacionDesc(List<Integer> estatuses);

    // Historial completo de un usuario específico -- para el acordeón
    // "Cartas generadas" en su ficha.
    List<AvisoComiteEntity> findByWaterUser_AguaUsuarioIdAndEstatusInOrderByFolioNotificacionDesc(Integer aguaUsuarioId, List<Integer> estatuses);

    // Búsqueda de una carta por su folio (el folio se repite entre tipos de carta).
    List<AvisoComiteEntity> findByFolioNotificacion(Integer folioNotificacion);
}
