package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.CargoAplicadoDto;
import com.mx.uvas.watersystem.dto.WaterReceiptDto;
import com.mx.uvas.watersystem.dto.WaterReceiptPaymentDto;
import com.mx.uvas.watersystem.helpers.WaterHelper;
import com.mx.uvas.watersystem.helpers.WaterUserHelper;
import com.mx.uvas.watersystem.mapping.WaterReceiptMapper;
import com.mx.uvas.watersystem.model.*;
import com.mx.uvas.watersystem.repositories.IWaterReceiptRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserAnnualPaymentRepository;
import com.mx.uvas.watersystem.repositories.IWaterAgreementRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserChargePaymentRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserChargeRepository;
import com.mx.uvas.watersystem.response.WaterReceiptRestResponse;
import com.mx.uvas.watersystem.services.IWaterReceiptService;
import com.mx.uvas.watersystem.helpers.WaterReceiptHelper;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static com.mx.uvas.watersystem.utils.Constants.*;

@Transactional
@Service
@Slf4j
@AllArgsConstructor
public class WaterReceiptService implements IWaterReceiptService {

    private final IWaterReceiptRepository waterReceiptRepository;
    private final WaterReceiptHelper waterReceiptHelper;
    private final WaterHelper waterHelper;
    private final WaterUserHelper waterUserHelper;
    private final WaterReceiptMapper waterReceiptMapper;
    private final IWaterUserAnnualPaymentRepository waterUserAnnualPaymentRepository;
    private final IWaterUserChargeRepository waterUserChargeRepository;
    private final IWaterUserChargePaymentRepository waterUserChargePaymentRepository;
    private final IWaterAgreementRepository waterAgreementRepository;
    private final AvisoAdeudoService avisoAdeudoService;
    private final AdeudoLuzService adeudoLuzService;

    @Override
    @Transactional
    public ResponseEntity<WaterReceiptRestResponse> findAllByEstatus() {
        return findWaterReceipts(waterReceiptRepository.findAllByEstatus(), RECIBOS);
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseEntity<WaterReceiptRestResponse> findByRangoFechas(java.time.LocalDate desde, java.time.LocalDate hasta) {
        WaterReceiptRestResponse response = new WaterReceiptRestResponse();
        try {
            java.time.LocalDate d = desde != null ? desde : java.time.LocalDate.of(1900, 1, 1);
            java.time.LocalDate h = hasta != null ? hasta : java.time.LocalDate.of(2999, 12, 31);
            List<WaterReceiptEntity> recibos = waterReceiptRepository.findByRangoFechas(d, h);
            List<WaterReceiptDto> dtos = recibos.stream().map(waterReceiptMapper::entityToDto).toList();
            adjuntarCargosAplicados(dtos);
            response.setData(dtos);
            response.addMetadata(OK_RESPONSE_MESSAGE, CODIGO_OO, RECIBOS + " - " + ENCONTRADOS);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (Exception e) {
            response.addMetadata(ERROR_RESPONSE_MESSAGE, CODIGO_MENOS_O1, ERROR_AL_CONSULTAR + " - " + RECIBOS);
            log.error("Error al consultar: {}", e.getMessage());
            return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    @Transactional
    public ResponseEntity<WaterReceiptRestResponse> findByNoFolioOrNoUsuario(Integer noFolio) {
        return findWaterReceipts(waterReceiptRepository.findByNoFolioOrNoUsuario(noFolio), RECIBOS);
    }

    @Override
    @Transactional
    public ResponseEntity<WaterReceiptRestResponse> findByNoUsuario(Integer noUser) {
        return findWaterReceipts(waterReceiptRepository.findByNoUsuario(noUser), RECIBOS);
    }

    // findByNoFolio del repositorio ya existía (lo usa AvisoAdeudoService al
    // validar folioReciboVinculado) pero no estaba expuesto por su cuenta --
    // aquí sí importa distinguir "no existe" (lista vacía, se resuelve como
    // 404 en findWaterReceipts) de un folio real, por eso se envuelve como
    // lista de 0 o 1 en vez de usar directo la entidad (puede venir null).
    @Override
    @Transactional
    public ResponseEntity<WaterReceiptRestResponse> findByNoFolioExacto(Integer noFolio) {
        WaterReceiptEntity existente = waterReceiptRepository.findByNoFolio(noFolio);
        List<WaterReceiptEntity> lista = existente != null ? List.of(existente) : List.of();
        return findWaterReceipts(lista, RECIBOS);
    }

    @Override
    @Transactional(readOnly = true)
    public Integer siguienteFolio() {
        // Los folios del sistema empiezan en 100,001: los de talonario impresos
        // son números menores a 100,000 (van en ~7,900), así nunca se cruzan.
        Integer max = waterReceiptRepository.maxFolioEnRango(PRIMER_FOLIO_SISTEMA, TOPE_FOLIO_SISTEMA);
        return max != null ? max + 1 : PRIMER_FOLIO_SISTEMA;
    }

    private static final int PRIMER_FOLIO_SISTEMA = 100_001;
    private static final int TOPE_FOLIO_SISTEMA = 9_999_999;

    @Override
    public WaterReceiptDto create(WaterReceiptDto request) {
        WaterUserEntity user = waterHelper.getWaterUser(request.getWaterUser().getNoUsuario());
        CatalogOptionsEntity concepto = waterHelper.getCatalogOptionOrThrow(request.getConceptoId());

        WaterReceiptEntity waterReceiptToPersist = waterReceiptHelper.buildWaterReceiptEntity(request, user,concepto);
        List<WaterUserChargePaymentEntity> abonosPendientes = createReceiptPayments(request.getWaterReceiptPayment(), waterReceiptToPersist, user);

        WaterReceiptEntity receiptPersist = waterReceiptRepository.save(waterReceiptToPersist);
        //user = waterUserHelper.updateWaterUserEstatus(request.getWaterUser(),user);
        guardarAniosPagados(request.getAniosPagados(), user);
        guardarAbonosACargos(abonosPendientes, receiptPersist);
        aplicarConvenioDelRecibo(request, receiptPersist, user);
        verificarLineas(request, receiptPersist, "creado");
        log.info("Receipt saved id:{}",receiptPersist.getAguaReciboId());

        return waterReceiptMapper.entityToDto(receiptPersist);
    }

    // "Convenio / acuerdo" de la captura del recibo (pedido de Ely: muchas
    // veces el acuerdo se anota informalmente al cobrar, pero no deja de ser
    // un convenio). Tres casos: (1) viene un convenio existente -> se liga
    // el recibo y el texto se agrega a su comentario; (2) crearConvenio ->
    // se crea un convenio nuevo con ese texto, origen RECIBO; (3) nada.
    // Es idempotente al editar: no duplica convenios ni repite el mismo
    // texto en el comentario.
    private void aplicarConvenioDelRecibo(WaterReceiptDto request, WaterReceiptEntity recibo, WaterUserEntity user) {
        String texto = request.getConvenioComentario() != null ? request.getConvenioComentario().trim() : "";
        String etiqueta = "[" + (recibo.getFecha() != null
                ? recibo.getFecha().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) : "")
                + " · recibo " + recibo.getNoFolio() + "] ";

        WaterAgreementEntity convenioFinal = null;
        Integer convenioId = request.getAguaConvenioId() != null ? request.getAguaConvenioId() : recibo.getAguaConvenioId();
        if (convenioId != null) {
            Optional<WaterAgreementEntity> opt = waterAgreementRepository.findById(convenioId);
            if (opt.isPresent() && opt.get().getWaterUser() != null
                    && opt.get().getWaterUser().getAguaUsuarioId().equals(user.getAguaUsuarioId())) {
                WaterAgreementEntity c = opt.get();
                recibo.setAguaConvenioId(c.getAguaConvenioId());
                if (!texto.isEmpty() && (c.getComentario() == null || !c.getComentario().contains(texto))) {
                    c.setComentario((c.getComentario() == null || c.getComentario().isBlank() ? "" : c.getComentario() + "\n")
                            + etiqueta + texto);
                    waterAgreementRepository.save(c);
                }
                waterReceiptRepository.save(recibo);
                convenioFinal = c;
            }
        } else if (Boolean.TRUE.equals(request.getCrearConvenio())) {
            // Se crea aunque el comentario venga vacío: antes, sin comentario,
            // no se guardaba nada y no había manera de saberlo.
            WaterAgreementEntity nuevo = WaterAgreementEntity.builder()
                    .fecha(recibo.getFecha())
                    .motivo("Acuerdo registrado en el recibo folio " + recibo.getNoFolio())
                    .comentario(texto.isEmpty() ? null : texto)
                    .fechaCompromisoPago(request.getConvenioFechaCompromiso())
                    .origen("RECIBO")
                    .estatus(1)
                    .userIdAdd(1)
                    .dateAdd(LocalDateTime.now())
                    .waterUser(user)
                    .build();
            convenioFinal = waterAgreementRepository.save(nuevo);
            recibo.setAguaConvenioId(convenioFinal.getAguaConvenioId());
            waterReceiptRepository.save(recibo);
        }

        // Fecha compromiso: si se captura, se (re)define también en un convenio existente.
        if (convenioFinal != null && request.getConvenioFechaCompromiso() != null
                && !request.getConvenioFechaCompromiso().equals(convenioFinal.getFechaCompromisoPago())) {
            convenioFinal.setFechaCompromisoPago(request.getConvenioFechaCompromiso());
            waterAgreementRepository.save(convenioFinal);
        }

        // Adeudo del convenio: el capturado; si falta, el de la carta ligada o el calculado.
        if (convenioFinal != null) {
            if (request.getConvenioAdeudo() != null) {
                convenioFinal.setAdeudo(request.getConvenioAdeudo());
                waterAgreementRepository.save(convenioFinal);
            } else if (convenioFinal.getAdeudo() == null) {
                Double calculado = null;
                if (request.getAvisoAdeudoIdConvenio() != null) {
                    calculado = avisoAdeudoService.adeudoDeCarta(request.getAvisoAdeudoIdConvenio());
                }
                if (calculado == null) {
                    try {
                        calculado = adeudoLuzService.calcularParaUsuarios(List.of(user.getAguaUsuarioId())).stream()
                                .findFirst().map(d -> d.getAdeudoTotal()).orElse(null);
                    } catch (Exception e) {
                        log.warn("No se pudo calcular el adeudo del convenio: {}", e.getMessage());
                    }
                }
                if (calculado != null) {
                    convenioFinal.setAdeudo(calculado);
                    waterAgreementRepository.save(convenioFinal);
                }
            }
        }

        // Liga el convenio a la carta elegida (se cierra por convenio y el
        // convenio queda con su folio/ciclo, para generar la 2da si incumple).
        if (convenioFinal != null && request.getAvisoAdeudoIdConvenio() != null) {
            boolean ligado = avisoAdeudoService.ligarConvenioDeRecibo(request.getAvisoAdeudoIdConvenio(), convenioFinal);
            if (!ligado) {
                log.warn("No se pudo ligar el convenio {} a la carta {} (otra persona o cancelada)",
                        convenioFinal.getAguaConvenioId(), request.getAvisoAdeudoIdConvenio());
            }
        }
    }

    // v11 (sept. 2026, pedido explícito de Ely -- "en su caso es elegir en
    // el pago el cargo a liquidar"): cada línea del recibo puede traer
    // opcionalmente un cargoALiquidarId (elegido a mano en la pantalla de
    // captura, ver select "Cargo a liquidar" en new-receipt). Se guarda el
    // abono YA con el recibo persistido (necesita su ID para la FK
    // recibo_id) -- por eso se arma la lista de abonos pendientes durante
    // createReceiptPayments() y se guarda aparte, después del save() del
    // recibo. Reemplaza el intento anterior de adivinar automáticamente por
    // concepto+año (terminamos usando el ID de catálogo equivocado -- 108
    // en vez de 79 -- precisamente el tipo de error que este selector
    // evita).
    private void guardarAbonosACargos(List<WaterUserChargePaymentEntity> abonosPendientes, WaterReceiptEntity receiptPersist) {
        for (WaterUserChargePaymentEntity abono : abonosPendientes) {
            abono.setWaterReceipt(receiptPersist);
            waterUserChargePaymentRepository.save(abono);
            log.info("Abono de {} aplicado al cargo {} desde el recibo {}",
                    abono.getMontoAplicado(), abono.getCargo().getAguaUsuarioCargoId(), receiptPersist.getNoFolio());
            try {
                avisoAdeudoService.cartaCobradaPorCargo(abono.getCargo(), abono.getAguaUsuarioCargoPagoId(),
                        abono.getMontoAplicado() != null ? abono.getMontoAplicado() : 0d, receiptPersist.getNoFolio());
            } catch (Exception e) {
                log.warn("No se pudo marcar la carta como cobrada: {}", e.getMessage());
            }
        }
    }

    // Si la línea trae cargoALiquidarId, arma (sin guardar todavía) el abono
    // correspondiente -- validando que el cargo exista, sea de este mismo
    // usuario, y todavía tenga saldo. Si algo no cuadra, se ignora
    // silenciosamente (con log) y el recibo se captura igual: nunca debe
    // bloquear el guardado del pago por un cargo mal elegido.
    private WaterUserChargePaymentEntity construirAbonoSiAplica(WaterReceiptPaymentDto paymentDto, WaterUserEntity user) {
        Integer cargoId = paymentDto.getCargoALiquidarId();
        if (cargoId == null) {
            return null;
        }
        Optional<WaterUserChargeEntity> cargoOpt = waterUserChargeRepository.findById(cargoId);
        if (cargoOpt.isEmpty()) {
            log.warn("Cargo a liquidar {} no existe -- se ignora, el recibo se captura igual", cargoId);
            return null;
        }
        WaterUserChargeEntity cargo = cargoOpt.get();
        if (cargo.getWaterUser() == null || !cargo.getWaterUser().getAguaUsuarioId().equals(user.getAguaUsuarioId())) {
            log.warn("Cargo a liquidar {} no pertenece al usuario {} -- se ignora", cargoId, user.getNoUsuario());
            return null;
        }
        double saldo = cargo.getSaldo();
        if (saldo <= 0) {
            log.warn("Cargo a liquidar {} ya no tiene saldo pendiente -- se ignora", cargoId);
            return null;
        }
        double montoAplicado = Math.min(paymentDto.getMontoAplicado() != null ? paymentDto.getMontoAplicado() : 0d, saldo);
        if (montoAplicado <= 0) {
            return null;
        }
        return WaterUserChargePaymentEntity.builder()
                .cargo(cargo)
                .montoAplicado(montoAplicado)
                // Fecha real del pago (la de la línea del recibo), no la del
                // momento en que se captura/edita -- importa al ligar cargos
                // con un recibo viejo.
                .fechaPago(fechaPagoDeLinea(paymentDto))
                .estatus(1)
                .userIdAdd(1)
                .dateAdd(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                .build();
    }

    // Diagnóstico: avisa en el log si el recibo guardado trae menos líneas que las recibidas.
    private void verificarLineas(WaterReceiptDto request, WaterReceiptEntity guardado, String accion) {
        int recibidas = request.getWaterReceiptPayment() != null ? request.getWaterReceiptPayment().size() : 0;
        int guardadas = guardado.getWaterReceiptPayment() != null ? guardado.getWaterReceiptPayment().size() : 0;
        if (recibidas != guardadas) {
            log.error("Recibo {} {}: llegaron {} líneas y quedaron {}", guardado.getNoFolio(), accion, recibidas, guardadas);
        } else {
            log.info("Recibo {} {} con {} líneas", guardado.getNoFolio(), accion, guardadas);
        }
    }

    private LocalDateTime fechaPagoDeLinea(WaterReceiptPaymentDto paymentDto) {
        try {
            if (paymentDto.getFechaPagoStr() != null) {
                return LocalDateTime.parse(paymentDto.getFechaPagoStr(), java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
            }
        } catch (Exception e) {
            log.warn("No se pudo leer la fecha de pago de la línea ({}); se usa la actual", paymentDto.getFechaPagoStr());
        }
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    // Edita un recibo ya existente -- incluye todo lo que trae el formulario
    // de captura (usuario, folio, fecha, concepto, comité, tipo de pago,
    // montos aplicados por año). Los pagos se reemplazan por completo: como
    // la relación tiene orphanRemoval=true, basta con vaciar la colección y
    // volver a construirla -- Hibernate borra los que ya no estén y crea los
    // nuevos al hacer flush.
    @Override
    public ResponseEntity<WaterReceiptRestResponse> update(Integer id, WaterReceiptDto request) {
        WaterReceiptRestResponse response = new WaterReceiptRestResponse();
        try {
            WaterReceiptEntity existente = waterReceiptRepository.findById(id)
                    .orElseThrow(() -> new NoSuchElementException("No se encontró el recibo con el ID: " + id));

            WaterUserEntity user = waterHelper.getWaterUser(request.getWaterUser().getNoUsuario());
            CatalogOptionsEntity concepto = waterHelper.getCatalogOptionOrThrow(request.getConceptoId());

            waterReceiptHelper.actualizarWaterReceiptEntity(existente, request, user, concepto);

            // Los abonos a cargos que este recibo ya tenía se desligan de sus
            // líneas ANTES de reemplazar las líneas (que se borran y se
            // vuelven a crear), y se vuelven a ligar abajo con la línea nueva
            // que apunta al mismo cargo.
            List<WaterUserChargePaymentEntity> abonosExistentes =
                    waterUserChargePaymentRepository.findByWaterReceipt_AguaReciboIdAndEstatus(id, 1);
            abonosExistentes.forEach(a -> a.setWaterReceiptPayment(null));
            waterUserChargePaymentRepository.saveAllAndFlush(abonosExistentes);

            if (existente.getWaterReceiptPayment() != null) {
                existente.getWaterReceiptPayment().clear();
            } else {
                existente.setWaterReceiptPayment(new HashSet<>());
            }
            // Al EDITAR también se aplican los "cargo a liquidar" elegidos,
            // sin duplicar: si este mismo recibo ya tenía un abono sobre ese
            // cargo, se conserva (con su monto) y solo se re-liga a la línea
            // elegida. No se borran abonos existentes al editar.
            List<WaterReceiptPaymentEntity> creadas = new ArrayList<>();
            List<WaterUserChargePaymentEntity> abonosPendientes =
                    createReceiptPayments(request.getWaterReceiptPayment(), existente, user, creadas);

            java.util.Set<Integer> cargosYaAbonados = new HashSet<>();
            List<WaterUserChargePaymentEntity> relig = new ArrayList<>();
            List<WaterReceiptPaymentDto> lineas = request.getWaterReceiptPayment();
            for (int i = 0; i < lineas.size(); i++) {
                Integer cargoId = lineas.get(i).getCargoALiquidarId();
                if (cargoId == null) continue;
                for (WaterUserChargePaymentEntity ab : abonosExistentes) {
                    if (ab.getWaterReceiptPayment() == null && ab.getCargo() != null
                            && cargoId.equals(ab.getCargo().getAguaUsuarioCargoId())) {
                        ab.setWaterReceiptPayment(creadas.get(i));
                        relig.add(ab);
                        cargosYaAbonados.add(cargoId);
                        break;
                    }
                }
            }
            abonosPendientes = abonosPendientes.stream()
                    .filter(a -> !cargosYaAbonados.contains(a.getCargo().getAguaUsuarioCargoId()))
                    .toList();

            WaterReceiptEntity receiptPersist = waterReceiptRepository.save(existente);
            guardarAniosPagados(request.getAniosPagados(), user);
            waterUserChargePaymentRepository.saveAll(relig);
            guardarAbonosACargos(abonosPendientes, receiptPersist);
            aplicarConvenioDelRecibo(request, receiptPersist, user);
            verificarLineas(request, receiptPersist, "actualizado");
            log.info("Receipt updated id:{}", receiptPersist.getAguaReciboId());

            response.setData(List.of(waterReceiptMapper.entityToDto(receiptPersist)));
            response.addMetadata(OK_RESPONSE_MESSAGE, CODIGO_OO, "Recibo actualizado correctamente");
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (NoSuchElementException e) {
            response.addMetadata(ERROR_RESPONSE_MESSAGE, CODIGO_MENOS_O1, e.getMessage());
            return new ResponseEntity<>(response, HttpStatus.NOT_FOUND);
        } catch (Exception e) {
            response.addMetadata(ERROR_RESPONSE_MESSAGE, CODIGO_MENOS_O1, "Error al actualizar el recibo");
            log.error("Error al actualizar recibo: {}", e.getMessage());
            return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    public WaterReceiptDto createCancelled(WaterReceiptDto request) {
        WaterReceiptEntity waterReceiptToPersist = waterReceiptHelper.buildWaterReceiptCancelledEntity(request);
        WaterReceiptEntity receiptPersist = waterReceiptRepository.save(waterReceiptToPersist);

        log.info("Receipt saved id:{}",receiptPersist.getAguaReciboId());

        return waterReceiptMapper.entityToDto(receiptPersist);
    }

    // Devuelve los abonos a cargos pendientes de guardar (todavía sin
    // recibo asignado -- ver guardarAbonosACargos()), armados a partir de
    // cada línea que haya traído cargoALiquidarId.
    private List<WaterUserChargePaymentEntity> createReceiptPayments(List<WaterReceiptPaymentDto> paymentDtos, WaterReceiptEntity waterReceiptToPersist, WaterUserEntity user) {
        return createReceiptPayments(paymentDtos, waterReceiptToPersist, user, new ArrayList<>());
    }

    // "creadas" recibe las líneas del recibo en el mismo orden que paymentDtos
    // (para poder ligar cada abono con su línea al editar).
    private List<WaterUserChargePaymentEntity> createReceiptPayments(List<WaterReceiptPaymentDto> paymentDtos, WaterReceiptEntity waterReceiptToPersist, WaterUserEntity user,
                                                                      List<WaterReceiptPaymentEntity> creadas) {
        List<WaterUserChargePaymentEntity> abonosPendientes = new ArrayList<>();
        for (WaterReceiptPaymentDto paymentDto : paymentDtos) {
            CatalogOptionsEntity comite = waterHelper.getCatalogOptionOrThrow(paymentDto.getComiteId());
            CatalogOptionsEntity tipoPago = waterHelper.getCatalogOptionOrThrow(paymentDto.getTipoPagoId());
            CatalogOptionsEntity concepto = waterHelper.getCatalogOptionOrThrow(paymentDto.getConceptoId());
            WaterReceiptPaymentEntity payment = waterReceiptHelper.buildWaterReceiptPaymentEntity(paymentDto, waterReceiptToPersist, comite, tipoPago,concepto);
            waterReceiptToPersist.addPayment(payment);
            waterReceiptToPersist.updatePayments();
            creadas.add(payment);

            WaterUserChargePaymentEntity abono = construirAbonoSiAplica(paymentDto, user);
            if (abono != null) {
                abono.setWaterReceiptPayment(payment);
                abonosPendientes.add(abono);
            }
        }
        return abonosPendientes;
    }

    // Agrega a cada recibo los cargos (Aviso, Mantenimiento, Multa...) a los
    // que se le aplicó dinero, en consultas por lotes (no una por recibo).
    private void adjuntarCargosAplicados(List<WaterReceiptDto> dtos) {
        if (dtos == null || dtos.isEmpty()) return;
        java.util.Map<Integer, List<CargoAplicadoDto>> porRecibo = new java.util.HashMap<>();
        List<Integer> ids = dtos.stream().map(WaterReceiptDto::getAguaReciboId).filter(java.util.Objects::nonNull).toList();
        for (int i = 0; i < ids.size(); i += 1000) {
            List<Integer> lote = ids.subList(i, Math.min(i + 1000, ids.size()));
            for (WaterUserChargePaymentEntity p : waterUserChargePaymentRepository.findActivosByReciboIds(lote)) {
                var c = new CargoAplicadoDto();
                c.setAguaUsuarioCargoId(p.getCargo().getAguaUsuarioCargoId());
                c.setConcepto(p.getCargo().getConcepto() != null ? p.getCargo().getConcepto().getNombre() : null);
                c.setDescripcion(p.getCargo().getDescripcion());
                c.setMontoAplicado(p.getMontoAplicado());
                c.setReciboPagoId(p.getWaterReceiptPayment() != null ? p.getWaterReceiptPayment().getAguaReciboPagoId() : null);
                porRecibo.computeIfAbsent(p.getWaterReceipt().getAguaReciboId(), k -> new ArrayList<>()).add(c);
            }
        }
        dtos.forEach(d -> d.setCargosAplicados(porRecibo.getOrDefault(d.getAguaReciboId(), List.of())));
        // Además, cada línea del recibo indica el cargo que liquidó (si se ligó).
        java.util.Map<Integer, CargoAplicadoDto> porLinea = new java.util.HashMap<>();
        for (List<CargoAplicadoDto> lista : porRecibo.values()) {
            lista.stream().filter(c -> c.getReciboPagoId() != null).forEach(c -> porLinea.put(c.getReciboPagoId(), c));
        }
        dtos.forEach(d -> {
            if (d.getWaterReceiptPayment() == null) return;
            d.getWaterReceiptPayment().forEach(l -> {
                CargoAplicadoDto c = porLinea.get(l.getAguaReciboPagoId());
                if (c != null) {
                    l.setCargoALiquidarId(c.getAguaUsuarioCargoId());
                    l.setCargoDescripcion(c.getDescripcion());
                }
            });
        });
    }

    private ResponseEntity<WaterReceiptRestResponse> findWaterReceipts(List<WaterReceiptEntity> waterReceipts, String receiptType) {
        WaterReceiptRestResponse response = new WaterReceiptRestResponse();
        try {
            if (waterReceipts.isEmpty()) {
                throw new NoSuchElementException(receiptType + " - " + NO_ENCONTRADOS);
            }
            List<WaterReceiptDto> waterReceiptDtos = waterReceipts.stream()
                    .map(waterReceiptMapper::entityToDto)
                    .toList();
            adjuntarCargosAplicados(waterReceiptDtos);

            response.setData(waterReceiptDtos);
            response.addMetadata(OK_RESPONSE_MESSAGE, CODIGO_OO, receiptType + " - " + ENCONTRADOS);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (NoSuchElementException e) {
            response.addMetadata(ERROR_RESPONSE_MESSAGE, CODIGO_MENOS_O1, receiptType + " - " + NO_ENCONTRADOS);
            return new ResponseEntity<>(response, HttpStatus.NOT_FOUND);
        } catch (Exception e) {
            response.addMetadata(ERROR_RESPONSE_MESSAGE, CODIGO_MENOS_O1, ERROR_AL_CONSULTAR + " - " + RECIBOS);
            log.error("Error al consultar: {}", e.getMessage());
            return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private void guardarAniosPagados(List<Integer> anios, WaterUserEntity user) {
        if (anios == null || anios.isEmpty()) return;
        for (Integer anio : anios) {
            boolean existe = waterUserAnnualPaymentRepository.existsByWaterUser_AguaUsuarioIdAndAnio(user.getAguaUsuarioId(), anio);

            if (!existe) {
                WaterUserAnnualPaymentEntity entity =
                        WaterUserAnnualPaymentEntity.builder()
                                .waterUser(user)
                                .anio(anio)
                                .fechaValidacion(LocalDate.now())
                                .estatus(1)
                                .userIdAdd(1)
                                .dateAdd(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                                .build();
                waterUserAnnualPaymentRepository.save(entity);
            }
        }
    }
}
