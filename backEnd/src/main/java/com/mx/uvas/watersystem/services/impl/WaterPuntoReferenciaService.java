package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.WaterPuntoReferenciaDto;
import com.mx.uvas.watersystem.model.WaterPuntoReferenciaEntity;
import com.mx.uvas.watersystem.repositories.IWaterPuntoReferenciaRepository;
import com.mx.uvas.watersystem.response.WaterPuntoReferenciaRestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.CurrentUserService;
import com.mx.uvas.watersystem.utils.ResponseHandler;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

// Puntos de referencia del mapa (escuela, pozo, templo, jardin).
@Service
@AllArgsConstructor
public class WaterPuntoReferenciaService {

    private final IWaterPuntoReferenciaRepository repository;
    private final CurrentUserService currentUserService;

    @Transactional(readOnly = true)
    public ResponseEntity<WaterPuntoReferenciaRestResponse> listar() {
        WaterPuntoReferenciaRestResponse response = new WaterPuntoReferenciaRestResponse();
        try {
            response.setData(repository.findByEstatusOrderByNombreAsc(1).stream().map(this::aDto).toList());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Puntos encontrados");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar los puntos de referencia", e);
        }
    }

    @Transactional
    public ResponseEntity<WaterPuntoReferenciaRestResponse> guardar(Integer id, WaterPuntoReferenciaDto dto) {
        WaterPuntoReferenciaRestResponse response = new WaterPuntoReferenciaRestResponse();
        try {
            WaterPuntoReferenciaEntity p;
            if (id == null) {
                if (dto.getTipo() == null || dto.getLat() == null || dto.getLng() == null) {
                    return ResponseHandler.handleBadRequest(response, "Tipo y ubicacion son obligatorios");
                }
                p = WaterPuntoReferenciaEntity.builder()
                        .userIdAdd(currentUserService.getCurrentUserId())
                        .dateAdd(LocalDateTime.now())
                        .build();
            } else {
                p = repository.findById(id).orElse(null);
                if (p == null) return ResponseHandler.handleNotFoundException(response, "Punto no encontrado: " + id);
            }
            if (dto.getTipo() != null) p.setTipo(dto.getTipo());
            if (dto.getNombre() != null) p.setNombre(dto.getNombre().trim());
            if (dto.getLat() != null) p.setLat(dto.getLat());
            if (dto.getLng() != null) p.setLng(dto.getLng());
            repository.save(p);
            response.setData(List.of(aDto(p)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Punto guardado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al guardar el punto de referencia", e);
        }
    }

    @Transactional
    public ResponseEntity<WaterPuntoReferenciaRestResponse> eliminar(Integer id) {
        WaterPuntoReferenciaRestResponse response = new WaterPuntoReferenciaRestResponse();
        try {
            WaterPuntoReferenciaEntity p = repository.findById(id).orElse(null);
            if (p == null) return ResponseHandler.handleNotFoundException(response, "Punto no encontrado: " + id);
            p.setEstatus(0);
            repository.save(p);
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Punto eliminado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al eliminar el punto de referencia", e);
        }
    }

    private WaterPuntoReferenciaDto aDto(WaterPuntoReferenciaEntity p) {
        WaterPuntoReferenciaDto d = new WaterPuntoReferenciaDto();
        d.setPuntoId(p.getPuntoId());
        d.setTipo(p.getTipo());
        d.setNombre(p.getNombre());
        d.setLat(p.getLat());
        d.setLng(p.getLng());
        return d;
    }
}
