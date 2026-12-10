package com.mx.uvas.watersystem.mapping;

import com.mx.uvas.watersystem.dto.AvisoComiteDto;
import com.mx.uvas.watersystem.dto.AvisoComiteFotoDto;
import com.mx.uvas.watersystem.model.AvisoComiteEntity;
import com.mx.uvas.watersystem.model.AvisoComiteFotoEntity;
import org.springframework.stereotype.Component;

@Component
public class AvisoComiteMapper {

    public AvisoComiteDto entityToDto(AvisoComiteEntity entity) {
        var dto = new AvisoComiteDto();
        dto.setAvisoComiteId(entity.getAvisoComiteId());
        dto.setFolioNotificacion(entity.getFolioNotificacion());
        dto.setNombreUsuarioTitular(entity.getNombreUsuarioTitular());
        dto.setNoCasa(entity.getNoCasa());
        dto.setNoCasaTexto(entity.getNoCasaTexto());
        dto.setDomicilioToma(entity.getDomicilioToma());
        dto.setAsunto(entity.getAsunto());
        dto.setMotivo(entity.getMotivo());
        dto.setResolucion(entity.getResolucion());
        dto.setFechaLimite(entity.getFechaLimite());
        dto.setResultado(entity.getResultado());
        dto.setFechaResultado(entity.getFechaResultado());
        dto.setComentarioResultado(entity.getComentarioResultado());
        dto.setPlazoVencido(entity.getResultado() == null && entity.getFechaLimite() != null
                && entity.getFechaLimite().isBefore(java.time.LocalDate.now()) && !entity.estaCancelada());
        dto.setDateAdd(entity.getDateAdd());
        if (entity.getWaterUser() != null) {
            dto.setAguaUsuarioId(entity.getWaterUser().getAguaUsuarioId());
            dto.setNoUsuario(entity.getWaterUser().getNoUsuario());
        }

        dto.setCancelado(entity.estaCancelada());
        dto.setEntregado(entity.getFechaEntrega() != null);
        dto.setFechaEntrega(entity.getFechaEntrega());
        dto.setTipoEntrega(entity.getTipoEntrega());
        dto.setNombreReceptor(entity.getNombreReceptor());
        dto.setParentescoReceptor(entity.getParentescoReceptor());
        dto.setNombreNotificador(entity.getNombreNotificador());
        dto.setNombreTestigo1(entity.getNombreTestigo1());
        dto.setNombreTestigo2(entity.getNombreTestigo2());
        dto.setComentarioEntrega(entity.getComentarioEntrega());
        return dto;
    }

    // Fotos de respaldo de la entrega -- ver AvisoComiteFotoEntity.
    public AvisoComiteFotoDto fotoEntityToDto(AvisoComiteFotoEntity entity) {
        var dto = new AvisoComiteFotoDto();
        dto.setFotoId(entity.getFotoId());
        dto.setNombreArchivo(entity.getNombreArchivo());
        dto.setNombreOriginal(entity.getNombreOriginal());
        dto.setContentType(entity.getContentType());
        dto.setDateAdd(entity.getDateAdd());
        if (entity.getAvisoComite() != null) {
            dto.setAvisoComiteId(entity.getAvisoComite().getAvisoComiteId());
        }
        return dto;
    }
}
