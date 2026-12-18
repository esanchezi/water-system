package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.WaterUserCondonationDto;
import com.mx.uvas.watersystem.model.WaterUserCondonationEntity;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import com.mx.uvas.watersystem.repositories.IWaterUserCondonationRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserRepository;
import com.mx.uvas.watersystem.response.WaterUserCondonationRestResponse;
import com.mx.uvas.watersystem.services.IWaterUserCondonationService;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.ResponseHandler;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

// Condonaciones de la aportación de luz (año completo, meses o monto). Ver
// WaterUserCondonationEntity y AjustesLuz (cómo se aplican al adeudo).
@Service
@AllArgsConstructor
public class WaterUserCondonationService implements IWaterUserCondonationService {

    private static final String MOTIVO_NEGOCIO_SIN_RENTA = "NEGOCIO_SIN_RENTA";

    private final IWaterUserCondonationRepository condonationRepository;
    private final IWaterUserRepository waterUserRepository;

    @Override
    @Transactional(readOnly = true)
    public ResponseEntity<WaterUserCondonationRestResponse> findByNoUser(Integer noUser) {
        WaterUserCondonationRestResponse response = new WaterUserCondonationRestResponse();
        try {
            response.setData(condonationRepository.findByNoUser(noUser).stream().map(this::entityToDto).toList());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Condonaciones encontradas");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar las condonaciones", e);
        }
    }

    @Override
    @Transactional
    public ResponseEntity<WaterUserCondonationRestResponse> create(Integer aguaUsuarioId, WaterUserCondonationDto dto) {
        WaterUserCondonationRestResponse response = new WaterUserCondonationRestResponse();
        try {
            Optional<WaterUserEntity> userOpt = waterUserRepository.findById(aguaUsuarioId);
            if (userOpt.isEmpty()) {
                return ResponseHandler.handleNotFoundException(response, "Usuario no encontrado");
            }
            String error = validar(dto, userOpt.get());
            if (error != null) {
                return ResponseHandler.handleBadRequest(response, error);
            }

            WaterUserCondonationEntity entity = WaterUserCondonationEntity.builder()
                    .waterUser(userOpt.get())
                    .anio(dto.getAnio())
                    .tipo(dto.getTipo())
                    .meses(WaterUserCondonationEntity.MESES.equals(dto.getTipo()) ? dto.getMeses() : null)
                    .monto(WaterUserCondonationEntity.MONTO.equals(dto.getTipo()) ? dto.getMonto() : null)
                    .motivo(dto.getMotivo())
                    .observaciones(dto.getObservaciones())
                    .fecha(dto.getFecha() != null ? dto.getFecha() : LocalDate.now())
                    .estatus(1)
                    .userIdAdd(1)
                    .dateAdd(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                    .build();
            condonationRepository.save(entity);

            return findByNoUser(userOpt.get().getNoUsuario());
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al registrar la condonación", e);
        }
    }

    @Override
    @Transactional
    public ResponseEntity<WaterUserCondonationRestResponse> deactivate(Integer condonacionId) {
        WaterUserCondonationRestResponse response = new WaterUserCondonationRestResponse();
        try {
            Optional<WaterUserCondonationEntity> optional = condonationRepository.findById(condonacionId);
            if (optional.isEmpty()) {
                return ResponseHandler.handleNotFoundException(response, "Registro no encontrado");
            }
            WaterUserCondonationEntity entity = optional.get();
            entity.setEstatus(0);
            entity.setUserIdUpdate(1);
            entity.setDateUpdate(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
            condonationRepository.save(entity);
            return findByNoUser(entity.getWaterUser().getNoUsuario());
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al dar de baja la condonación", e);
        }
    }

    // null = válido; si no, el mensaje que se le muestra a quien captura.
    private String validar(WaterUserCondonationDto dto, WaterUserEntity user) {
        if (dto.getAnio() == null || dto.getAnio() < 2000) return "Indica el año";
        String tipo = dto.getTipo();
        if (!WaterUserCondonationEntity.ANIO_COMPLETO.equals(tipo) && !WaterUserCondonationEntity.MESES.equals(tipo)
                && !WaterUserCondonationEntity.MONTO.equals(tipo)) {
            return "Tipo de condonación no válido";
        }
        if (WaterUserCondonationEntity.MESES.equals(tipo) && (dto.getMeses() == null || dto.getMeses() < 1 || dto.getMeses() > 12)) {
            return "Los meses a condonar deben ser de 1 a 12";
        }
        if (WaterUserCondonationEntity.MONTO.equals(tipo) && (dto.getMonto() == null || dto.getMonto() <= 0)) {
            return "El monto a condonar debe ser mayor a cero";
        }
        if (dto.getMotivo() == null || dto.getMotivo().isBlank()) return "Indica el motivo";
        // Condonar por "negocio sin renta" solo aplica a negocios cuyo local no se renta.
        if (MOTIVO_NEGOCIO_SIN_RENTA.equals(dto.getMotivo())
                && (!Boolean.TRUE.equals(user.getEsNegocio()) || Boolean.TRUE.equals(user.getLocalRentadoPorUsuario()))) {
            return "Ese motivo aplica solo a negocios cuyo local no se renta";
        }
        return null;
    }

    private WaterUserCondonationDto entityToDto(WaterUserCondonationEntity e) {
        WaterUserCondonationDto dto = new WaterUserCondonationDto();
        dto.setCondonacionId(e.getCondonacionId());
        dto.setAnio(e.getAnio());
        dto.setTipo(e.getTipo());
        dto.setMeses(e.getMeses());
        dto.setMonto(e.getMonto());
        dto.setMotivo(e.getMotivo());
        dto.setObservaciones(e.getObservaciones());
        dto.setFecha(e.getFecha());
        dto.setEstatus(e.getEstatus());
        return dto;
    }
}
