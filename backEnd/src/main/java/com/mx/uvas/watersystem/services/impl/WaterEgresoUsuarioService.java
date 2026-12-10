package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.WaterEgresoRelacionadoDto;
import com.mx.uvas.watersystem.dto.WaterEgresoUsuarioDto;
import com.mx.uvas.watersystem.model.PersonEntity;
import com.mx.uvas.watersystem.model.WaterEgresoEntity;
import com.mx.uvas.watersystem.model.WaterEgresoUsuarioEntity;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import com.mx.uvas.watersystem.repositories.IWaterEgresoRepository;
import com.mx.uvas.watersystem.repositories.IWaterEgresoUsuarioRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserRepository;
import com.mx.uvas.watersystem.response.WaterEgresoRelacionadoRestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.CurrentUserService;
import com.mx.uvas.watersystem.utils.ResponseHandler;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

// Liga gastos (agua_egresos) con usuarios, solo como referencia (ver
// WaterEgresoUsuarioEntity).
@Service
@AllArgsConstructor
@Slf4j
public class WaterEgresoUsuarioService {

    private final IWaterEgresoUsuarioRepository relacionRepository;
    private final IWaterEgresoRepository egresoRepository;
    private final IWaterUserRepository userRepository;
    private final CurrentUserService currentUserService;

    // Reemplaza las relaciones de un gasto por la lista recibida. Si algun
    // usuario no trae monto, se reparte el monto del gasto en partes iguales.
    @Transactional
    public void guardar(WaterEgresoEntity egreso, List<WaterEgresoUsuarioDto> usuarios) {
        if (usuarios == null) return;   // null = no tocar; lista vacia = quitar todas
        relacionRepository.deleteAll(relacionRepository.findByEgreso_AguaEgresosIdAndEstatus(egreso.getAguaEgresosId(), 1));
        relacionRepository.flush();
        if (usuarios.isEmpty()) return;

        double parte = egreso.getMonto() != null
                ? Math.round(egreso.getMonto() / usuarios.size() * 100.0) / 100.0 : 0d;
        Set<Integer> vistos = new HashSet<>();
        for (WaterEgresoUsuarioDto u : usuarios) {
            if (u.getAguaUsuarioId() == null || !vistos.add(u.getAguaUsuarioId())) continue;
            WaterUserEntity usuario = userRepository.findById(u.getAguaUsuarioId())
                    .orElseThrow(() -> new NoSuchElementException("Usuario no encontrado: " + u.getAguaUsuarioId()));
            relacionRepository.save(WaterEgresoUsuarioEntity.builder()
                    .egreso(egreso)
                    .usuario(usuario)
                    .motivo(u.getMotivo() != null && !u.getMotivo().isBlank() ? u.getMotivo() : "OTRO")
                    .monto(u.getMonto() != null ? u.getMonto() : parte)
                    .nota(u.getNota() != null && !u.getNota().isBlank() ? u.getNota().trim() : null)
                    .estatus(1)
                    .userIdAdd(currentUserService.getCurrentUserId())
                    .dateAdd(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                    .build());
        }
    }

    // Usuarios ligados a cada gasto (para listas de gastos).
    @Transactional(readOnly = true)
    public Map<Integer, List<WaterEgresoUsuarioDto>> deGastos(Collection<Integer> egresoIds) {
        if (egresoIds == null || egresoIds.isEmpty()) return Map.of();
        return relacionRepository.findByEgreso_AguaEgresosIdInAndEstatus(new ArrayList<>(egresoIds), 1).stream()
                .collect(Collectors.groupingBy(r -> r.getEgreso().getAguaEgresosId(),
                        Collectors.mapping(this::aDto, Collectors.toList())));
    }

    // Reporte: gastos con usuarios ligados, con filtros opcionales.
    @Transactional(readOnly = true)
    public ResponseEntity<WaterEgresoRelacionadoRestResponse> relacionados(LocalDate desde, LocalDate hasta,
                                                                          String motivo, Integer aguaUsuarioId) {
        WaterEgresoRelacionadoRestResponse response = new WaterEgresoRelacionadoRestResponse();
        try {
            Map<Integer, WaterEgresoRelacionadoDto> porGasto = new LinkedHashMap<>();
            for (WaterEgresoUsuarioEntity r : relacionRepository.findAllActivas()) {
                WaterEgresoEntity e = r.getEgreso();
                if (desde != null && (e.getFechaPago() == null || e.getFechaPago().isBefore(desde))) continue;
                if (hasta != null && (e.getFechaPago() == null || e.getFechaPago().isAfter(hasta))) continue;
                if (motivo != null && !motivo.isBlank() && !motivo.equalsIgnoreCase(r.getMotivo())) continue;
                WaterEgresoRelacionadoDto d = porGasto.computeIfAbsent(e.getAguaEgresosId(), k -> aRelacionado(e));
                d.getUsuarios().add(aDto(r));
            }
            List<WaterEgresoRelacionadoDto> lista = porGasto.values().stream()
                    .filter(d -> aguaUsuarioId == null
                            || d.getUsuarios().stream().anyMatch(u -> aguaUsuarioId.equals(u.getAguaUsuarioId())))
                    .sorted(Comparator.comparing(WaterEgresoRelacionadoDto::getFechaPago,
                            Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();
            response.setData(lista);
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Egresos relacionados encontrados");
            return ResponseEntity.ok(response);
        } catch (Exception ex) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar los egresos relacionados", ex);
        }
    }

    private WaterEgresoRelacionadoDto aRelacionado(WaterEgresoEntity e) {
        WaterEgresoRelacionadoDto d = new WaterEgresoRelacionadoDto();
        d.setAguaEgresosId(e.getAguaEgresosId());
        d.setFechaPago(e.getFechaPago());
        d.setConceptoNombre(e.getConcepto() != null ? e.getConcepto().getNombre() : null);
        d.setProveedor(e.getProveedor());
        d.setDescripcion(e.getDescripcion());
        d.setMonto(e.getMonto());
        PersonEntity p = e.getPersona();
        if (p != null) {
            d.setPersonaNombre(java.util.stream.Stream.of(p.getNombre(), p.getNombre2(), p.getApp(), p.getApm())
                    .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(" ")));
        }
        WaterEgresoEntity padre = e.getEgresoPadre();
        if (padre != null) d.setNoFolio(padre.getNoFolio());
        return d;
    }

    private WaterEgresoUsuarioDto aDto(WaterEgresoUsuarioEntity r) {
        WaterEgresoUsuarioDto d = new WaterEgresoUsuarioDto();
        WaterUserEntity u = r.getUsuario();
        d.setAguaUsuarioId(u.getAguaUsuarioId());
        d.setNoUsuario(u.getNoUsuario());
        if (u.getPerson() != null) {
            d.setNombre(java.util.stream.Stream.of(u.getPerson().getNombre(), u.getPerson().getNombre2(), u.getPerson().getApp(), u.getPerson().getApm())
                    .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(" ")));
        }
        d.setMotivo(r.getMotivo());
        d.setMonto(r.getMonto());
        d.setNota(r.getNota());
        return d;
    }
}
