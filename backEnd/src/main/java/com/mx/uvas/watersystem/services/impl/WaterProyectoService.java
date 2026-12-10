package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.WaterProyectoAsignarDto;
import com.mx.uvas.watersystem.dto.WaterProyectoDto;
import com.mx.uvas.watersystem.model.WaterEgresoEntity;
import com.mx.uvas.watersystem.model.WaterProyectoEntity;
import com.mx.uvas.watersystem.repositories.IWaterEgresoRepository;
import com.mx.uvas.watersystem.repositories.IWaterProyectoRepository;
import com.mx.uvas.watersystem.response.WaterProyectoRestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.CurrentUserService;
import com.mx.uvas.watersystem.utils.ResponseHandler;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

// Catalogo de proyectos y asignacion de gastos a un proyecto (informativo).
@Service
@AllArgsConstructor
public class WaterProyectoService {

    private final IWaterProyectoRepository proyectoRepository;
    private final IWaterEgresoRepository egresoRepository;
    private final CurrentUserService currentUserService;

    @Transactional(readOnly = true)
    public ResponseEntity<WaterProyectoRestResponse> listar() {
        WaterProyectoRestResponse response = new WaterProyectoRestResponse();
        try {
            response.setData(proyectoRepository.findByEstatusOrderByNombreAsc(1).stream().map(this::aDto).toList());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Proyectos encontrados");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar los proyectos", e);
        }
    }

    @Transactional
    public ResponseEntity<WaterProyectoRestResponse> guardar(Integer id, WaterProyectoDto dto) {
        WaterProyectoRestResponse response = new WaterProyectoRestResponse();
        try {
            if (dto.getNombre() == null || dto.getNombre().isBlank()) {
                return ResponseHandler.handleBadRequest(response, "El nombre del proyecto es obligatorio");
            }
            WaterProyectoEntity p;
            if (id == null) {
                p = WaterProyectoEntity.builder()
                        .userIdAdd(currentUserService.getCurrentUserId())
                        .dateAdd(LocalDateTime.now())
                        .build();
            } else {
                p = proyectoRepository.findById(id).orElse(null);
                if (p == null) return ResponseHandler.handleNotFoundException(response, "Proyecto no encontrado: " + id);
            }
            p.setNombre(dto.getNombre().trim());
            p.setDescripcion(dto.getDescripcion());
            if (dto.getTerminado() != null) p.setTerminado(dto.getTerminado());
            proyectoRepository.save(p);
            response.setData(List.of(aDto(p)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Proyecto guardado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al guardar el proyecto", e);
        }
    }

    // Quita el proyecto del catalogo y lo desliga de sus gastos.
    @Transactional
    public ResponseEntity<WaterProyectoRestResponse> desactivar(Integer id) {
        WaterProyectoRestResponse response = new WaterProyectoRestResponse();
        try {
            WaterProyectoEntity p = proyectoRepository.findById(id).orElse(null);
            if (p == null) return ResponseHandler.handleNotFoundException(response, "Proyecto no encontrado: " + id);
            p.setEstatus(0);
            proyectoRepository.save(p);
            for (WaterEgresoEntity e : egresoRepository.findAll()) {
                if (e.getProyecto() != null && id.equals(e.getProyecto().getProyectoId())) {
                    e.setProyecto(null);
                    egresoRepository.save(e);
                }
            }
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Proyecto eliminado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al eliminar el proyecto", e);
        }
    }

    // Asigna (o quita, con proyectoId null/0) el proyecto a varios gastos.
    @Transactional
    public ResponseEntity<WaterProyectoRestResponse> asignar(WaterProyectoAsignarDto req) {
        WaterProyectoRestResponse response = new WaterProyectoRestResponse();
        try {
            if (req.getEgresoIds() == null || req.getEgresoIds().isEmpty()) {
                return ResponseHandler.handleBadRequest(response, "No hay gastos seleccionados");
            }
            WaterProyectoEntity p = (req.getProyectoId() == null || req.getProyectoId() == 0) ? null
                    : proyectoRepository.findById(req.getProyectoId()).orElse(null);
            if (req.getProyectoId() != null && req.getProyectoId() != 0 && p == null) {
                return ResponseHandler.handleNotFoundException(response, "Proyecto no encontrado: " + req.getProyectoId());
            }
            for (WaterEgresoEntity e : egresoRepository.findAllById(req.getEgresoIds())) {
                e.setProyecto(p);
                egresoRepository.save(e);
            }
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Gastos asignados");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al asignar el proyecto", e);
        }
    }

    // Uso desde el alta/edicion de un gasto: null = no tocar, 0 = quitar.
    @Transactional
    public void asignarUno(WaterEgresoEntity gasto, Integer proyectoId) {
        if (proyectoId == null) return;
        gasto.setProyecto(proyectoId == 0 ? null : proyectoRepository.findById(proyectoId).orElse(null));
        egresoRepository.save(gasto);
    }

    private WaterProyectoDto aDto(WaterProyectoEntity p) {
        WaterProyectoDto d = new WaterProyectoDto();
        d.setProyectoId(p.getProyectoId());
        d.setNombre(p.getNombre());
        d.setDescripcion(p.getDescripcion());
        d.setTerminado(p.getTerminado());
        return d;
    }
}
