package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.WaterUserCutDto;
import com.mx.uvas.watersystem.model.WaterUserCutEntity;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import com.mx.uvas.watersystem.repositories.IWaterUserCutRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserRepository;
import com.mx.uvas.watersystem.response.WaterUserCutRestResponse;
import com.mx.uvas.watersystem.services.IWaterUserCutService;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.ResponseHandler;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

// Cortes del servicio y su reconexión. Ver WaterUserCutEntity y AjustesLuz.
@Service
@AllArgsConstructor
public class WaterUserCutService implements IWaterUserCutService {

    private final IWaterUserCutRepository cutRepository;
    private final IWaterUserRepository waterUserRepository;

    @Override
    @Transactional(readOnly = true)
    public ResponseEntity<WaterUserCutRestResponse> findByNoUser(Integer noUser) {
        WaterUserCutRestResponse response = new WaterUserCutRestResponse();
        try {
            response.setData(cutRepository.findByNoUser(noUser).stream().map(this::entityToDto).toList());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Cortes encontrados");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar los cortes", e);
        }
    }

    @Override
    @Transactional
    public ResponseEntity<WaterUserCutRestResponse> create(Integer aguaUsuarioId, WaterUserCutDto dto) {
        WaterUserCutRestResponse response = new WaterUserCutRestResponse();
        try {
            Optional<WaterUserEntity> userOpt = waterUserRepository.findById(aguaUsuarioId);
            if (userOpt.isEmpty()) {
                return ResponseHandler.handleNotFoundException(response, "Usuario no encontrado");
            }
            if (dto.getFechaCorte() == null) {
                return ResponseHandler.handleBadRequest(response, "Indica la fecha del corte");
            }
            // Un solo corte abierto a la vez: antes hay que registrar la reconexión del anterior.
            boolean abierto = cutRepository.findByNoUser(userOpt.get().getNoUsuario()).stream()
                    .anyMatch(c -> Integer.valueOf(1).equals(c.getEstatus()) && c.getFechaReconexion() == null);
            if (abierto) {
                return ResponseHandler.handleBadRequest(response, "Ya hay un corte sin reconexión: registra primero la reconexión");
            }

            cutRepository.save(WaterUserCutEntity.builder()
                    .waterUser(userOpt.get())
                    .fechaCorte(dto.getFechaCorte())
                    .motivo(dto.getMotivo())
                    .estatus(1)
                    .userIdAdd(1)
                    .dateAdd(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                    .build());
            return findByNoUser(userOpt.get().getNoUsuario());
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al registrar el corte", e);
        }
    }

    @Override
    @Transactional
    public ResponseEntity<WaterUserCutRestResponse> reconnect(Integer corteId, WaterUserCutDto dto) {
        WaterUserCutRestResponse response = new WaterUserCutRestResponse();
        try {
            Optional<WaterUserCutEntity> optional = cutRepository.findById(corteId);
            if (optional.isEmpty()) {
                return ResponseHandler.handleNotFoundException(response, "Corte no encontrado");
            }
            WaterUserCutEntity entity = optional.get();
            LocalDate reconexion = dto.getFechaReconexion();
            if (reconexion == null || reconexion.isBefore(entity.getFechaCorte())) {
                return ResponseHandler.handleBadRequest(response, "La reconexión debe ser una fecha posterior al corte");
            }
            entity.setFechaReconexion(reconexion);
            entity.setUserIdUpdate(1);
            entity.setDateUpdate(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
            cutRepository.save(entity);
            return findByNoUser(entity.getWaterUser().getNoUsuario());
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al registrar la reconexión", e);
        }
    }

    @Override
    @Transactional
    public ResponseEntity<WaterUserCutRestResponse> deactivate(Integer corteId) {
        WaterUserCutRestResponse response = new WaterUserCutRestResponse();
        try {
            Optional<WaterUserCutEntity> optional = cutRepository.findById(corteId);
            if (optional.isEmpty()) {
                return ResponseHandler.handleNotFoundException(response, "Corte no encontrado");
            }
            WaterUserCutEntity entity = optional.get();
            entity.setEstatus(0);
            entity.setUserIdUpdate(1);
            entity.setDateUpdate(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
            cutRepository.save(entity);
            return findByNoUser(entity.getWaterUser().getNoUsuario());
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al dar de baja el corte", e);
        }
    }

    private WaterUserCutDto entityToDto(WaterUserCutEntity e) {
        WaterUserCutDto dto = new WaterUserCutDto();
        dto.setCorteId(e.getCorteId());
        dto.setFechaCorte(e.getFechaCorte());
        dto.setFechaReconexion(e.getFechaReconexion());
        dto.setMotivo(e.getMotivo());
        dto.setEstatus(e.getEstatus());
        return dto;
    }
}
