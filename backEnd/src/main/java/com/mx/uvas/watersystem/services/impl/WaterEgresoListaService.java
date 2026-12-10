package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.WaterEgresoGastoListaDto;
import com.mx.uvas.watersystem.model.PersonEntity;
import com.mx.uvas.watersystem.model.WaterEgresoEntity;
import com.mx.uvas.watersystem.repositories.IWaterEgresoRepository;
import com.mx.uvas.watersystem.response.WaterEgresoGastoListaRestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.ResponseHandler;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// Lista plana de TODOS los gastos (lineas de vales, pendientes y vales directos).
@Service
@AllArgsConstructor
public class WaterEgresoListaService {

    private final IWaterEgresoRepository egresoRepository;
    private final WaterEgresoUsuarioService egresoUsuarioService;

    @Transactional(readOnly = true)
    public ResponseEntity<WaterEgresoGastoListaRestResponse> todos() {
        WaterEgresoGastoListaRestResponse response = new WaterEgresoGastoListaRestResponse();
        try {
            List<WaterEgresoGastoListaDto> filas = new ArrayList<>();

            for (WaterEgresoEntity vale : egresoRepository.findCabecerasActivas()) {
                boolean hayLineas = false;
                if (vale.getLineas() != null) {
                    for (WaterEgresoEntity l : vale.getLineas()) {
                        if (l.getEstatus() == null || l.getEstatus() != 1) continue;
                        hayLineas = true;
                        filas.add(fila(l, "EN_VALE", vale));
                    }
                }
                if (!hayLineas) filas.add(fila(vale, "VALE_DIRECTO", vale));
            }
            for (WaterEgresoEntity g : egresoRepository.findGastosPendientes()) {
                filas.add(fila(g, "PENDIENTE", null));
            }

            var usuarios = egresoUsuarioService.deGastos(
                    filas.stream().map(WaterEgresoGastoListaDto::getAguaEgresosId).toList());
            filas.forEach(f -> f.setUsuarios(usuarios.getOrDefault(f.getAguaEgresosId(), List.of())));

            filas.sort(Comparator.comparing(WaterEgresoGastoListaDto::getFechaPago,
                    Comparator.nullsLast(Comparator.reverseOrder())));

            response.setData(filas);
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Gastos encontrados");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar todos los gastos", e);
        }
    }

    private WaterEgresoGastoListaDto fila(WaterEgresoEntity e, String situacion, WaterEgresoEntity vale) {
        WaterEgresoGastoListaDto d = new WaterEgresoGastoListaDto();
        d.setAguaEgresosId(e.getAguaEgresosId());
        d.setFechaPago(e.getFechaPago());
        d.setConceptoId(e.getConcepto() != null ? e.getConcepto().getCatalogoOpcionesId() : null);
        d.setConceptoNombre(e.getConcepto() != null ? e.getConcepto().getNombre() : null);
        d.setPersonaId(e.getPersona() != null ? e.getPersona().getPersonaId() : null);
        d.setTipoComprobanteId(e.getTipoComprobante() != null ? e.getTipoComprobante().getCatalogoOpcionesId() : null);
        d.setProveedor(e.getProveedor());
        PersonEntity p = e.getPersona();
        if (p != null) {
            d.setPersonaNombre(Stream.of(p.getNombre(), p.getNombre2(), p.getApp(), p.getApm())
                    .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(" ")));
        }
        d.setDescripcion(e.getDescripcion());
        d.setTipoComprobanteNombre(e.getTipoComprobante() != null ? e.getTipoComprobante().getNombre() : null);
        d.setMonto(e.getMonto());
        d.setSituacion(situacion);
        if (e.getProyecto() != null) {
            d.setProyectoId(e.getProyecto().getProyectoId());
            d.setProyectoNombre(e.getProyecto().getNombre());
        }
        if (vale != null) {
            d.setValeId(vale.getAguaEgresosId());
            d.setValeFolio(vale.getNoFolio());
            d.setValeDescripcion(vale.getDescripcion());
            d.setValeProveedor(vale.getProveedor());
            // Un vale de un solo pago sin concepto propio en la linea hereda el de la cabecera.
            if (d.getConceptoNombre() == null && vale.getConcepto() != null) d.setConceptoNombre(vale.getConcepto().getNombre());
        }
        return d;
    }
}
