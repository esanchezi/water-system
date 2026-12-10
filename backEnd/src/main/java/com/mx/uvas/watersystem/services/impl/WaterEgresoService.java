package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.WaterEgresoDto;
import com.mx.uvas.watersystem.dto.WaterEgresoEmitirDto;
import com.mx.uvas.watersystem.dto.WaterEgresoFusionarDto;
import com.mx.uvas.watersystem.dto.WaterEgresoGastoDto;
import com.mx.uvas.watersystem.dto.WaterEgresoMarcarDto;
import com.mx.uvas.watersystem.helpers.WaterEgresoHelper;
import com.mx.uvas.watersystem.helpers.WaterHelper;
import com.mx.uvas.watersystem.mapping.WaterEgresoMapper;
import com.mx.uvas.watersystem.model.CatalogOptionsEntity;
import com.mx.uvas.watersystem.model.WaterEgresoEntity;
import com.mx.uvas.watersystem.repositories.IWaterEgresoRepository;
import com.mx.uvas.watersystem.response.WaterEgresoGastoRestResponse;
import com.mx.uvas.watersystem.response.WaterEgresoRestResponse;
import com.mx.uvas.watersystem.services.IWaterEgresoService;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.ResponseHandler;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;

@Transactional
@Service
@Slf4j
@AllArgsConstructor
public class WaterEgresoService implements IWaterEgresoService {

    private final IWaterEgresoRepository waterEgresoRepository;
    private final WaterEgresoMapper waterEgresoMapper;
    private final WaterEgresoHelper waterEgresoHelper;
    private final WaterHelper waterHelper;
    private final WaterEgresoUsuarioService egresoUsuarioService;
    private final WaterProyectoService proyectoService;

    private static final String EGRESOS_FOUND_MESSAGE = "Egresos encontrados";
    private static final String EGRESO_FOUND_MESSAGE = "Egreso encontrado";
    private static final String EGRESO_NOT_FOUND_MESSAGE = "No se encontró el egreso";
    private static final String ERROR_SEARCHING_EGRESOS_MESSAGE = "Error al consultar egresos";
    private static final String EGRESO_CREATED_MESSAGE = "Egreso registrado correctamente";
    private static final String ERROR_CREATING_EGRESO_MESSAGE = "Error al registrar el egreso";
    private static final String EGRESO_DEACTIVATED_MESSAGE = "Egreso desactivado";
    private static final String EGRESO_MARCADO_MESSAGE = "Vale actualizado";
    private static final String ERROR_MARCANDO_EGRESO_MESSAGE = "Error al actualizar las banderas del vale";
    private static final String MONTO_O_LINEAS_REQUIRED_MESSAGE = "Debe capturar el monto del vale (si no lleva líneas) o al menos una línea de categoría";
    private static final String CONCEPTO_REQUIRED_SIN_LINEAS_MESSAGE = "Un vale sin líneas debe llevar una categoría";
    private static final String GASTOS_FOUND_MESSAGE = "Gastos pendientes encontrados";
    private static final String ERROR_SEARCHING_GASTOS_MESSAGE = "Error al consultar gastos pendientes";
    private static final String GASTO_CREATED_MESSAGE = "Gasto registrado correctamente";
    private static final String ERROR_CREATING_GASTO_MESSAGE = "Error al registrar el gasto";
    private static final String GASTO_ACTUALIZADO_MESSAGE = "Gasto actualizado correctamente";
    private static final String ERROR_ACTUALIZANDO_GASTO_MESSAGE = "Error al actualizar el gasto";
    private static final String GASTO_NO_PENDIENTE_MESSAGE = "El gasto no existe o ya no está pendiente (puede que ya se haya incluido en un vale)";
    private static final String GASTOS_REQUIRED_MESSAGE = "Debe seleccionar al menos un gasto pendiente o un vale ya emitido";
    private static final String GASTOS_NOT_FOUND_MESSAGE = "Alguno de los gastos seleccionados ya no está disponible (verifique que sigan pendientes)";
    private static final String VALE_EMITIDO_MESSAGE = "Vale emitido correctamente";
    private static final String ERROR_EMITIENDO_VALE_MESSAGE = "Error al emitir el vale";
    private static final String VALES_REQUIRED_MESSAGE = "Debe seleccionar al menos dos vales para fusionar";
    private static final String VALES_NOT_FOUND_MESSAGE = "Alguno de los vales seleccionados ya no está disponible (verifique que sigan activos y sin fusionar)";
    private static final String VALE_FUSIONADO_MESSAGE = "Vales fusionados correctamente";
    private static final String ERROR_FUSIONANDO_VALE_MESSAGE = "Error al fusionar los vales";

    @Override
    public ResponseEntity<WaterEgresoRestResponse> findAll() {
        return handleFindAll(waterEgresoRepository.findCabecerasActivas());
    }

    @Override
    public ResponseEntity<WaterEgresoRestResponse> findById(Integer id) {
        WaterEgresoRestResponse response = new WaterEgresoRestResponse();
        try {
            return waterEgresoRepository.findCabeceraById(id)
                    .map(entity -> {
                        response.setData(List.of(waterEgresoMapper.entityToDto(entity)));
                        response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, EGRESO_FOUND_MESSAGE);
                        return new ResponseEntity<>(response, HttpStatus.OK);
                    })
                    .orElseGet(() -> ResponseHandler.handleNotFoundException(response, EGRESO_NOT_FOUND_MESSAGE + " [ID: " + id + "]"));
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, ERROR_SEARCHING_EGRESOS_MESSAGE, e);
        }
    }

    @Override
    public ResponseEntity<WaterEgresoRestResponse> create(WaterEgresoDto request) {
        WaterEgresoRestResponse response = new WaterEgresoRestResponse();
        try {
            boolean hayLineas = request.getLineas() != null && !request.getLineas().isEmpty();

            // Un vale puede ser "simple": una sola cosa, sin necesidad de
            // desglosarla en líneas (ej. un pago único con su propia factura).
            // En ese caso el monto y la categoría se toman directo de la
            // cabecera en vez de sumar/repetir líneas.
            if (!hayLineas) {
                if (request.getMonto() == null || request.getMonto() <= 0) {
                    return ResponseHandler.handleBadRequest(response, MONTO_O_LINEAS_REQUIRED_MESSAGE);
                }
                if (request.getConceptoId() == null) {
                    return ResponseHandler.handleBadRequest(response, CONCEPTO_REQUIRED_SIN_LINEAS_MESSAGE);
                }
            }

            Double montoTotal = hayLineas
                    ? waterEgresoHelper.calcularTotal(request.getLineas())
                    : request.getMonto();

            CatalogOptionsEntity tipoComprobante = request.getTipoComprobanteId() != null
                    ? waterHelper.getCatalogOptionOrThrow(request.getTipoComprobanteId())
                    : null;

            // Concepto opcional de la cabecera cuando hay líneas (solo aplica
            // cuando todo el vale es de una sola categoría, ej. Nómina, para
            // que no aparezca "sin categoría" en los reportes); obligatorio
            // cuando el vale es simple (sin líneas), ya validado arriba.
            CatalogOptionsEntity concepto = request.getConceptoId() != null
                    ? waterHelper.getCatalogOptionOrThrow(request.getConceptoId())
                    : null;

            WaterEgresoEntity cabecera = waterEgresoHelper.buildCabecera(request, tipoComprobante, concepto, montoTotal);

            if (hayLineas) {
                request.getLineas().forEach(lineaRequest ->
                        cabecera.getLineas().add(waterEgresoHelper.buildLinea(lineaRequest, cabecera)));
            }

            waterEgresoRepository.save(cabecera);

            response.setData(List.of(waterEgresoMapper.entityToDto(cabecera)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, EGRESO_CREATED_MESSAGE);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (NoSuchElementException e) {
            return ResponseHandler.handleNotFoundException(response, e.getMessage());
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, ERROR_CREATING_EGRESO_MESSAGE, e);
        }
    }

    @Override
    public ResponseEntity<WaterEgresoRestResponse> deactivate(Integer id) {
        WaterEgresoRestResponse response = new WaterEgresoRestResponse();
        try {
            return waterEgresoRepository.findCabeceraById(id)
                    .map(entity -> {
                        entity.setEstatus(0);
                        entity.setUserIdUpdate(1); // TODO: Keycloak
                        entity.setDateUpdate(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
                        waterEgresoRepository.save(entity);
                        response.setData(Collections.emptyList());
                        response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, EGRESO_DEACTIVATED_MESSAGE);
                        return new ResponseEntity<>(response, HttpStatus.OK);
                    })
                    .orElseGet(() -> ResponseHandler.handleNotFoundException(response, EGRESO_NOT_FOUND_MESSAGE + " [ID: " + id + "]"));
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al desactivar egreso", e);
        }
    }

    @Override
    public ResponseEntity<WaterEgresoRestResponse> marcar(Integer id, WaterEgresoMarcarDto request) {
        WaterEgresoRestResponse response = new WaterEgresoRestResponse();
        try {
            return waterEgresoRepository.findCabeceraById(id)
                    .map(entity -> {
                        if (request.getRevisado() != null) {
                            entity.setRevisado(request.getRevisado());
                        }
                        if (request.getValidadoFisico() != null) {
                            entity.setValidadoFisico(request.getValidadoFisico());
                        }
                        entity.setUserIdUpdate(1); // TODO: Keycloak
                        entity.setDateUpdate(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
                        waterEgresoRepository.save(entity);
                        response.setData(List.of(waterEgresoMapper.entityToDto(entity)));
                        response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, EGRESO_MARCADO_MESSAGE);
                        return new ResponseEntity<>(response, HttpStatus.OK);
                    })
                    .orElseGet(() -> ResponseHandler.handleNotFoundException(response, EGRESO_NOT_FOUND_MESSAGE + " [ID: " + id + "]"));
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, ERROR_MARCANDO_EGRESO_MESSAGE, e);
        }
    }

    private WaterEgresoGastoDto conUsuarios(WaterEgresoGastoDto dto) {
        dto.setUsuarios(egresoUsuarioService.deGastos(List.of(dto.getAguaEgresosId()))
                .getOrDefault(dto.getAguaEgresosId(), List.of()));
        return dto;
    }

    @Override
    public ResponseEntity<WaterEgresoGastoRestResponse> crearGasto(WaterEgresoGastoDto request) {
        WaterEgresoGastoRestResponse response = new WaterEgresoGastoRestResponse();
        try {
            WaterEgresoEntity gasto = waterEgresoHelper.buildGasto(request);
            waterEgresoRepository.save(gasto);
            egresoUsuarioService.guardar(gasto, request.getUsuarios());
            proyectoService.asignarUno(gasto, request.getProyectoId());

            response.setData(List.of(conUsuarios(waterEgresoMapper.gastoEntityToDto(gasto))));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, GASTO_CREATED_MESSAGE);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (NoSuchElementException e) {
            return ResponseHandler.handleNotFoundException(response, e.getMessage());
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, ERROR_CREATING_GASTO_MESSAGE, e);
        }
    }

    // El monto de un vale con lineas es siempre la suma de sus lineas activas.
    private void recalcularVale(WaterEgresoEntity vale) {
        if (vale == null || vale.getNivel() == null || vale.getNivel() != 1 || vale.getLineas() == null) return;
        double suma = vale.getLineas().stream()
                .filter(l -> l.getEstatus() != null && l.getEstatus() == 1)
                .mapToDouble(l -> l.getMonto() != null ? l.getMonto() : 0d).sum();
        vale.setMonto(suma);
        waterEgresoRepository.save(vale);
    }

    // Quita un gasto (pendiente o dentro de un vale): se desactiva, no se borra.
    @Override
    public ResponseEntity<WaterEgresoGastoRestResponse> desactivarGasto(Integer id) {
        WaterEgresoGastoRestResponse response = new WaterEgresoGastoRestResponse();
        try {
            WaterEgresoEntity gasto = waterEgresoRepository.findById(id).orElse(null);
            if (gasto == null || gasto.getNivel() == null || gasto.getNivel() != 2
                    || gasto.getEstatus() == null || gasto.getEstatus() != 1) {
                return ResponseHandler.handleNotFoundException(response, "El gasto no existe o ya fue quitado [ID: " + id + "]");
            }
            gasto.setEstatus(0);
            gasto.setUserIdUpdate(1); // TODO: Keycloak
            gasto.setDateUpdate(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
            waterEgresoRepository.save(gasto);
            recalcularVale(gasto.getEgresoPadre());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Gasto quitado");
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al quitar el gasto", e);
        }
    }

    // Edita los datos de un vale ya emitido. Con lineas, el monto se recalcula
    // solo; sin lineas (un solo pago) se toma el monto capturado.
    @Override
    public ResponseEntity<WaterEgresoRestResponse> actualizarVale(Integer id, WaterEgresoDto request) {
        WaterEgresoRestResponse response = new WaterEgresoRestResponse();
        try {
            WaterEgresoEntity vale = waterEgresoRepository.findById(id).orElse(null);
            if (vale == null || vale.getNivel() == null || vale.getNivel() != 1
                    || vale.getEstatus() == null || vale.getEstatus() != 1) {
                return ResponseHandler.handleNotFoundException(response, EGRESO_NOT_FOUND_MESSAGE + " [ID: " + id + "]");
            }
            waterEgresoHelper.actualizarCabecera(vale, request);
            boolean sinLineas = vale.getLineas() == null || vale.getLineas().stream()
                    .noneMatch(l -> l.getEstatus() != null && l.getEstatus() == 1);
            if (sinLineas && request.getMonto() != null) vale.setMonto(request.getMonto());
            waterEgresoRepository.save(vale);
            if (!sinLineas) recalcularVale(vale);
            response.setData(List.of(waterEgresoMapper.entityToDto(vale)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Vale actualizado");
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (NoSuchElementException e) {
            return ResponseHandler.handleNotFoundException(response, e.getMessage());
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al actualizar el vale", e);
        }
    }

    // Agrega un gasto directo a un vale ya emitido (ej. acomodar los pagos de luz
    // de meses anteriores). El monto del vale crece con el gasto; si el vale era
    // de un solo pago (sin lineas), el monto original se conserva y se le suma.
    @Override
    public ResponseEntity<WaterEgresoGastoRestResponse> crearGastoEnVale(Integer valeId, WaterEgresoGastoDto request) {
        WaterEgresoGastoRestResponse response = new WaterEgresoGastoRestResponse();
        try {
            WaterEgresoEntity vale = waterEgresoRepository.findById(valeId).orElse(null);
            if (vale == null || vale.getNivel() == null || vale.getNivel() != 1
                    || vale.getEgresoPadre() != null || vale.getEstatus() == null || vale.getEstatus() != 1) {
                return ResponseHandler.handleNotFoundException(response, "El vale no existe o ya no es un vale vigente [ID: " + valeId + "]");
            }
            // Vale de un solo pago (sin lineas): su pago original pasa a ser la primera
            // linea, para que los reportes que suman lineas no pierdan ese monto.
            if ((vale.getLineas() == null || vale.getLineas().isEmpty()) && vale.getMonto() != null && vale.getMonto() > 0) {
                WaterEgresoEntity original = WaterEgresoEntity.builder()
                        .valido(true).nivel(2).egresoPadre(vale)
                        .fechaPago(vale.getFechaPago()).fechaCompra(vale.getFechaCompra())
                        .monto(vale.getMonto()).descripcion(vale.getDescripcion())
                        .proveedor(vale.getProveedor()).concepto(vale.getConcepto())
                        .persona(vale.getPersona()).tipoComprobante(vale.getTipoComprobante())
                        .estatus(1).userIdAdd(vale.getUserIdAdd())
                        .dateAdd(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                        .build();
                waterEgresoRepository.save(original);
                if (vale.getLineas() == null) vale.setLineas(new ArrayList<>());
                vale.getLineas().add(original);
            }
            WaterEgresoEntity gasto = waterEgresoHelper.buildGasto(request);
            gasto.setEgresoPadre(vale);
            waterEgresoRepository.save(gasto);
            vale.getLineas().add(gasto);
            vale.setMonto((vale.getMonto() != null ? vale.getMonto() : 0d) + (gasto.getMonto() != null ? gasto.getMonto() : 0d));
            waterEgresoRepository.save(vale);
            egresoUsuarioService.guardar(gasto, request.getUsuarios());
            proyectoService.asignarUno(gasto, request.getProyectoId());

            response.setData(List.of(conUsuarios(waterEgresoMapper.gastoEntityToDto(gasto))));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Gasto agregado al vale");
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (NoSuchElementException e) {
            return ResponseHandler.handleNotFoundException(response, e.getMessage());
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al agregar el gasto al vale", e);
        }
    }

    @Override
    public ResponseEntity<WaterEgresoGastoRestResponse> actualizarGasto(Integer id, WaterEgresoGastoDto request) {
        WaterEgresoGastoRestResponse response = new WaterEgresoGastoRestResponse();
        try {
            return waterEgresoRepository.findById(id)
                    .filter(g -> g.getNivel() != null && g.getNivel() == 2
                            && g.getEstatus() != null && g.getEstatus() == 1)
                    .map(gasto -> {
                        waterEgresoHelper.actualizarGasto(gasto, request);
                        waterEgresoRepository.save(gasto);
                        recalcularVale(gasto.getEgresoPadre());
                        egresoUsuarioService.guardar(gasto, request.getUsuarios());
                        proyectoService.asignarUno(gasto, request.getProyectoId());
                        response.setData(List.of(conUsuarios(waterEgresoMapper.gastoEntityToDto(gasto))));
                        response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, GASTO_ACTUALIZADO_MESSAGE);
                        return new ResponseEntity<>(response, HttpStatus.OK);
                    })
                    .orElseGet(() -> ResponseHandler.handleNotFoundException(response, GASTO_NO_PENDIENTE_MESSAGE + " [ID: " + id + "]"));
        } catch (NoSuchElementException e) {
            return ResponseHandler.handleNotFoundException(response, e.getMessage());
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, ERROR_ACTUALIZANDO_GASTO_MESSAGE, e);
        }
    }

    @Override
    public ResponseEntity<WaterEgresoGastoRestResponse> findPendientes() {
        WaterEgresoGastoRestResponse response = new WaterEgresoGastoRestResponse();
        try {
            List<WaterEgresoEntity> gastos = waterEgresoRepository.findGastosPendientes();
            var dtos = gastos.isEmpty()
                    ? Collections.<WaterEgresoGastoDto>emptyList()
                    : gastos.stream()
                    .map(waterEgresoMapper::gastoEntityToDto)
                    .toList();

            // Usuarios ligados a cada gasto, en una sola consulta.
            var porGasto = egresoUsuarioService.deGastos(dtos.stream().map(WaterEgresoGastoDto::getAguaEgresosId).toList());
            dtos.forEach(d -> d.setUsuarios(porGasto.getOrDefault(d.getAguaEgresosId(), List.of())));

            response.setData(dtos);
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, GASTOS_FOUND_MESSAGE);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, ERROR_SEARCHING_GASTOS_MESSAGE, e);
        }
    }

    @Override
    public ResponseEntity<WaterEgresoRestResponse> emitirVale(WaterEgresoEmitirDto request) {
        WaterEgresoRestResponse response = new WaterEgresoRestResponse();
        try {
            boolean hayGastos = request.getGastoIds() != null && !request.getGastoIds().isEmpty();
            boolean hayVales = request.getValeIds() != null && !request.getValeIds().isEmpty();

            if (!hayGastos && !hayVales) {
                return ResponseHandler.handleBadRequest(response, GASTOS_REQUIRED_MESSAGE);
            }

            List<WaterEgresoEntity> gastos = hayGastos
                    ? waterEgresoRepository.findAllById(request.getGastoIds())
                    : new ArrayList<>();

            // Verifica que todos existan y que sigan pendientes (nivel = 2,
            // sin cabecera, activos): evita re-emitir un gasto que ya se
            // incluyó en otro vale por una condición de carrera.
            boolean gastosValidos = !hayGastos || (gastos.size() == request.getGastoIds().size()
                    && gastos.stream().allMatch(g ->
                            g.getNivel() != null && g.getNivel() == 2
                                    && g.getEgresoPadre() == null
                                    && g.getEstatus() != null && g.getEstatus() == 1));

            if (!gastosValidos) {
                return ResponseHandler.handleBadRequest(response, GASTOS_NOT_FOUND_MESSAGE);
            }

            // Vales ya emitidos que se incluyen junto con los gastos sueltos
            // (ej. el vale de nómina de Brandy que se junta con los gastos
            // pendientes de Francisca y Elizabeth en un solo "Pago de nómina
            // de mayo"). Bajan a nivel 2, igual que en una fusión.
            List<WaterEgresoEntity> vales = hayVales
                    ? waterEgresoRepository.findAllById(request.getValeIds())
                    : new ArrayList<>();

            boolean valesValidos = !hayVales || (vales.size() == request.getValeIds().size()
                    && vales.stream().allMatch(v ->
                            v.getNivel() != null && v.getNivel() == 1
                                    && v.getEgresoPadre() == null
                                    && v.getEstatus() != null && v.getEstatus() == 1));

            if (!valesValidos) {
                return ResponseHandler.handleBadRequest(response, VALES_NOT_FOUND_MESSAGE);
            }

            List<WaterEgresoEntity> todasLasLineas = new ArrayList<>(gastos);
            todasLasLineas.addAll(vales);

            Double montoTotal = waterEgresoHelper.calcularTotalGastos(todasLasLineas);

            CatalogOptionsEntity tipoComprobante = request.getTipoComprobanteId() != null
                    ? waterHelper.getCatalogOptionOrThrow(request.getTipoComprobanteId())
                    : null;

            // Concepto opcional de la cabecera: solo cuando todo el vale es de
            // una sola categoría (ej. Nómina), para que no aparezca "sin
            // categoría" en los reportes que agrupan por el concepto de la
            // cabecera en vez del de cada línea.
            CatalogOptionsEntity concepto = request.getConceptoId() != null
                    ? waterHelper.getCatalogOptionOrThrow(request.getConceptoId())
                    : null;

            WaterEgresoEntity cabecera = waterEgresoHelper.buildCabeceraEmision(request, tipoComprobante, concepto, montoTotal);
            cabecera.setLineas(todasLasLineas);

            gastos.forEach(g -> g.setEgresoPadre(cabecera));
            vales.forEach(v -> {
                v.setNivel(2);
                v.setEgresoPadre(cabecera);
            });

            waterEgresoRepository.save(cabecera);

            response.setData(List.of(waterEgresoMapper.entityToDto(cabecera)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, VALE_EMITIDO_MESSAGE);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (NoSuchElementException e) {
            return ResponseHandler.handleNotFoundException(response, e.getMessage());
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, ERROR_EMITIENDO_VALE_MESSAGE, e);
        }
    }

    @Override
    public ResponseEntity<WaterEgresoRestResponse> fusionarVales(WaterEgresoFusionarDto request) {
        WaterEgresoRestResponse response = new WaterEgresoRestResponse();
        try {
            if (request.getValeIds() == null || request.getValeIds().size() < 2) {
                return ResponseHandler.handleBadRequest(response, VALES_REQUIRED_MESSAGE);
            }

            List<WaterEgresoEntity> vales = waterEgresoRepository.findAllById(request.getValeIds());

            // Verifica que todos existan y sigan siendo vales de primer nivel,
            // activos y sin fusionar ya: evita fusionar dos veces el mismo vale
            // o uno que ya se incluyó en otro por una condición de carrera.
            boolean todosValidos = vales.size() == request.getValeIds().size()
                    && vales.stream().allMatch(v ->
                            v.getNivel() != null && v.getNivel() == 1
                                    && v.getEgresoPadre() == null
                                    && v.getEstatus() != null && v.getEstatus() == 1);

            if (!todosValidos) {
                return ResponseHandler.handleBadRequest(response, VALES_NOT_FOUND_MESSAGE);
            }

            Double montoTotal = waterEgresoHelper.calcularTotalGastos(vales);

            CatalogOptionsEntity tipoComprobante = request.getTipoComprobanteId() != null
                    ? waterHelper.getCatalogOptionOrThrow(request.getTipoComprobanteId())
                    : null;

            WaterEgresoEntity cabecera = waterEgresoHelper.buildCabeceraFusion(request, tipoComprobante, montoTotal);
            cabecera.setLineas(new ArrayList<>(vales));

            // Cada vale fusionado baja de nivel 1 a nivel 2 (ahora es línea del
            // vale nuevo); sus propios hijos (si tenía sub-líneas) no se tocan,
            // siguen apuntando a este mismo id sin importar su nuevo nivel.
            vales.forEach(v -> {
                v.setNivel(2);
                v.setEgresoPadre(cabecera);
            });

            waterEgresoRepository.save(cabecera);

            response.setData(List.of(waterEgresoMapper.entityToDto(cabecera)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, VALE_FUSIONADO_MESSAGE);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (NoSuchElementException e) {
            return ResponseHandler.handleNotFoundException(response, e.getMessage());
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, ERROR_FUSIONANDO_VALE_MESSAGE, e);
        }
    }

    private ResponseEntity<WaterEgresoRestResponse> handleFindAll(List<WaterEgresoEntity> egresos) {
        WaterEgresoRestResponse response = new WaterEgresoRestResponse();
        try {
            var dtos = egresos.isEmpty()
                    ? Collections.<WaterEgresoDto>emptyList()
                    : egresos.stream()
                    .map(waterEgresoMapper::entityToDto)
                    .toList();

            response.setData(dtos);
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, EGRESOS_FOUND_MESSAGE);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, ERROR_SEARCHING_EGRESOS_MESSAGE, e);
        }
    }
}
