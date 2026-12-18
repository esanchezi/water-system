package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.NegocioCuotaDto;
import com.mx.uvas.watersystem.dto.NegocioDto;
import com.mx.uvas.watersystem.model.*;
import com.mx.uvas.watersystem.repositories.*;
import com.mx.uvas.watersystem.response.RestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.CurrentUserService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

// Locales y su cuota por nivel. El local pertenece a una casa; su usuario
// (opcional, uno por local) es la fuente del giro, donde se vende y la
// ocupacion (ver NegocioDatosUsuario). Aquí se guardan los datos propios del
// local (tamaño, abre diario, mapa, nivel/ajuste) y al guardar se le asigna
// al usuario la cuota del nivel (ver NegocioCuotaUsuarioService).
@Service
@AllArgsConstructor
@Slf4j
public class NegocioService {

    private final IUsuarioNegocioRepository negocioRepository;
    private final IWaterUserRepository waterUserRepository;
    private final IWaterHouseRepository waterHouseRepository;
    private final ICatalogOptionsRepository catalogOptionsRepository;
    private final IReglaNivelNegocioRepository reglaRepository;
    private final INivelCuotaMontoRepository nivelRepository;
    private final NegocioCuotaCalculadora calculadora;
    private final AdeudoLuzService adeudoLuzService;
    private final CurrentUserService currentUserService;
    private final NegocioCuotaUsuarioService cuotaUsuarioService;
    private final NegocioDatosUsuario datosUsuario;

    // ---------- Sugerir / consultar ----------

    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<NegocioCuotaDto>> sugerir(NegocioDto dto) {
        RestResponse<NegocioCuotaDto> r = new RestResponse<>();
        try {
            resolverDesdeUsuario(dto);
            r.getData().add(calcular(dto));
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Cuota calculada");
        } catch (Exception e) {
            log.error("Error al sugerir cuota de negocio", e);
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Error al calcular la cuota");
        }
        return ResponseEntity.ok(r);
    }

    // Todos los locales activos (pantalla Locales y negocios).
    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<NegocioDto>> listar() {
        RestResponse<NegocioDto> r = new RestResponse<>();
        try {
            for (UsuarioNegocioEntity e : negocioRepository.findByEstatus(1)) {
                r.getData().add(aDto(e));
            }
            r.getData().sort(java.util.Comparator.comparing(x -> x.getNombre() == null ? "" : x.getNombre().toLowerCase()));
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Negocios consultados");
        } catch (Exception ex) {
            log.error("Error al listar negocios", ex);
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Error al listar los negocios");
        }
        return ResponseEntity.ok(r);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<NegocioDto>> porId(Integer negocioId) {
        RestResponse<NegocioDto> r = new RestResponse<>();
        try {
            negocioRepository.findById(negocioId).filter(e -> Integer.valueOf(1).equals(e.getEstatus()))
                    .ifPresent(e -> r.getData().add(aDto(e)));
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Negocio consultado");
        } catch (Exception ex) {
            log.error("Error al consultar negocio", ex);
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Error al consultar el negocio");
        }
        return ResponseEntity.ok(r);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<NegocioDto>> porCasa(Integer casaId) {
        RestResponse<NegocioDto> r = new RestResponse<>();
        try {
            for (UsuarioNegocioEntity e : negocioRepository.findByCasa_CasaIdAndEstatus(casaId, 1)) {
                r.getData().add(aDto(e));
            }
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Negocios de la casa");
        } catch (Exception ex) {
            log.error("Error al consultar negocios de la casa", ex);
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Error al consultar los negocios");
        }
        return ResponseEntity.ok(r);
    }

    // Negocios con punto propio para dibujarlos en el mapa de casas.
    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<com.mx.uvas.watersystem.dto.NegocioMapaDto>> mapa() {
        RestResponse<com.mx.uvas.watersystem.dto.NegocioMapaDto> r = new RestResponse<>();
        try {
            for (UsuarioNegocioEntity e : negocioRepository.findByEstatus(1)) {
                boolean propio = e.getLat() != null && e.getLng() != null;
                boolean casaConPunto = e.getCasa() != null && e.getCasa().getLat() != null && e.getCasa().getLng() != null;
                if (!propio && !casaConPunto) continue;
                NegocioDto d = aDto(e);
                com.mx.uvas.watersystem.dto.NegocioMapaDto m = new com.mx.uvas.watersystem.dto.NegocioMapaDto();
                m.setNegocioId(e.getUsuarioNegocioId());
                m.setAguaUsuarioId(e.getWaterUser() == null ? null : e.getWaterUser().getAguaUsuarioId());
                m.setCasaId(e.getCasa() == null ? null : e.getCasa().getCasaId());
                m.setEnCasa(!propio);
                m.setLat(propio ? e.getLat() : e.getCasa().getLat().doubleValue());
                m.setLng(propio ? e.getLng() : e.getCasa().getLng().doubleValue());
                m.setNombre(e.getNombre());
                m.setAlias(d.getUsuarioNombre());
                m.setEstadoPago(d.getEstadoPago());
                m.setGiro(d.getGiroNombre());
                if (d.getCuota() != null) {
                    m.setGrupo(d.getCuota().getGrupoNombre());
                    m.setNivel(d.getCuota().isNivelEspecial() ? "Especial" : d.getCuota().getNivelNombre());
                    m.setMensual(d.getCuota().getMensual());
                    m.setSinServicio(d.getCuota().isSinServicio());
                }
                r.getData().add(m);
            }
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Negocios del mapa");
        } catch (Exception ex) {
            log.error("Error al armar los negocios del mapa", ex);
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Error al armar los negocios del mapa");
        }
        return ResponseEntity.ok(r);
    }

    // Lo que el usuario ya dice de su negocio, para que el formulario del local lo
    // muestre en lectura (y avise si ya es responsable de otro local).
    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<com.mx.uvas.watersystem.dto.NegocioBaseUsuarioDto>> baseDeUsuario(Integer aguaUsuarioId) {
        RestResponse<com.mx.uvas.watersystem.dto.NegocioBaseUsuarioDto> r = new RestResponse<>();
        try {
            waterUserRepository.findById(aguaUsuarioId).ifPresent(u -> {
                com.mx.uvas.watersystem.dto.NegocioBaseUsuarioDto b = datosUsuario.base(u);
                negocioRepository.findFirstByWaterUser_AguaUsuarioIdAndEstatus(aguaUsuarioId, 1).ifPresent(n -> {
                    b.setNegocioIdExistente(n.getUsuarioNegocioId());
                    b.setNegocioNombreExistente(n.getNombre());
                });
                r.getData().add(b);
            });
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Datos del usuario");
        } catch (Exception ex) {
            log.error("Error al consultar los datos del usuario", ex);
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Error al consultar el usuario");
        }
        return ResponseEntity.ok(r);
    }

    // ---------- Guardar / baja ----------

    // negocioId null = alta nueva; con id = edición. El local pertenece a la
    // casa (dto.casaId); el usuario es opcional.
    @Transactional
    public ResponseEntity<RestResponse<NegocioDto>> guardar(Integer negocioId, NegocioDto dto) {
        RestResponse<NegocioDto> r = new RestResponse<>();
        try {
            UsuarioNegocioEntity existente = negocioId == null ? null : negocioRepository.findById(negocioId)
                    .orElseThrow(() -> new IllegalArgumentException("Negocio no encontrado"));
            Integer casaId = dto.getCasaId() != null ? dto.getCasaId()
                    : (existente != null && existente.getCasa() != null ? existente.getCasa().getCasaId() : null);
            // La casa es opcional (ej. una carniceria sin casa), pero entonces el local necesita su punto en el mapa.
            WaterHouseEntity casa = casaId == null ? null : waterHouseRepository.findById(casaId)
                    .orElseThrow(() -> new IllegalArgumentException("Casa no encontrada"));
            if (casa == null && (dto.getLat() == null || dto.getLng() == null)) {
                throw new IllegalArgumentException("Un local sin casa necesita su ubicacion en el mapa");
            }
            if (dto.getNombre() == null || dto.getNombre().isBlank()) {
                throw new IllegalArgumentException("Captura el nombre o referencia del local");
            }
            dto.setCasaId(casaId);
            WaterUserEntity usuario = dto.getAguaUsuarioId() == null ? null
                    : waterUserRepository.findById(dto.getAguaUsuarioId())
                    .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado"));
            if (usuario != null) {
                datosUsuario.validarLigable(usuario);
                negocioRepository.findFirstByWaterUser_AguaUsuarioIdAndEstatus(usuario.getAguaUsuarioId(), 1)
                        .filter(otro -> !otro.getUsuarioNegocioId().equals(negocioId))
                        .ifPresent(otro -> {
                            throw new IllegalArgumentException("El usuario #" + usuario.getNoUsuario()
                                    + " ya es responsable del local \"" + otro.getNombre() + "\": un usuario, un local");
                        });
                datosUsuario.aplicar(dto, usuario);
            }
            NegocioCuotaDto sugerida = calcular(dto);
            if (sugerida.isFaltaInformacion()) {
                throw new IllegalArgumentException("Faltan respuestas para calcular la cuota");
            }
            boolean ajuste = dto.getMontoEspecial() != null
                    || (dto.getNivelAsignadoId() != null && !dto.getNivelAsignadoId().equals(sugerida.getNivelId()));
            if (ajuste && (dto.getMotivoAjuste() == null || dto.getMotivoAjuste().isBlank())) {
                throw new IllegalArgumentException("El motivo es obligatorio cuando se asigna una cuota especial");
            }

            LocalDateTime ahora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            UsuarioNegocioEntity e = existente != null ? existente : UsuarioNegocioEntity.builder()
                    .fechaAlta(ahora).userIdAdd(currentUserService.getCurrentUserId()).dateAdd(ahora).build();
            e.setCasa(casa);
            e.setNombre(dto.getNombre().trim());
            e.setWaterUser(usuario);
            // Con usuario, giro / donde se vende / ocupacion viven en su ficha: no se duplican aqui.
            e.setGiro(usuario != null || dto.getGiroId() == null ? null
                    : catalogOptionsRepository.findById(dto.getGiroId()).orElse(null));
            e.setTieneLocal(usuario != null ? null : dto.getTieneLocal());
            e.setTipoOcupacion(usuario != null ? null : dto.getTipoOcupacion());
            e.setUsoAgua(dto.getUsoAgua());
            e.setAbreDiario(dto.getAbreDiario());
            e.setTamano(dto.getTamano());
            e.setLat(dto.getLat());
            e.setLng(dto.getLng());
            e.setNivelSugerido(sugerida.getNivelId() == null ? null : catalogOptionsRepository.findById(sugerida.getNivelId()).orElse(null));
            e.setNivelAsignado(dto.getNivelAsignadoId() == null ? null : catalogOptionsRepository.findById(dto.getNivelAsignadoId()).orElse(null));
            e.setMontoEspecial(dto.getMontoEspecial());
            e.setMotivoAjuste(ajuste ? dto.getMotivoAjuste() : null);
            e.setUserIdUpdate(currentUserService.getCurrentUserId());
            e.setDateUpdate(ahora);
            e = negocioRepository.save(e);

            // La cuota del local ES la cuota de su usuario: se le asigna la que aplica.
            NegocioDto guardado = aDto(e);
            String aviso = cuotaUsuarioService.asignarAlUsuario(e, guardado.getCuota());

            r.getData().add(guardado);
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE,
                    aviso == null ? "Negocio guardado" : "Negocio guardado. " + aviso);
        } catch (IllegalArgumentException ex) {
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, ex.getMessage());
        } catch (Exception ex) {
            log.error("Error al guardar negocio", ex);
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Error al guardar el negocio");
        }
        return ResponseEntity.ok(r);
    }

    @Transactional
    public ResponseEntity<RestResponse<NegocioDto>> desactivar(Integer negocioId) {
        RestResponse<NegocioDto> r = new RestResponse<>();
        negocioRepository.findById(negocioId).ifPresent(e -> {
            e.setEstatus(0);
            e.setUserIdUpdate(currentUserService.getCurrentUserId());
            e.setDateUpdate(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
            negocioRepository.save(e);
        });
        r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Negocio dado de baja");
        return ResponseEntity.ok(r);
    }

    // ---------- Niveles y reglas (administración) ----------

    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<NivelCuotaMontoEntity>> niveles() {
        RestResponse<NivelCuotaMontoEntity> r = new RestResponse<>();
        r.getData().addAll(nivelRepository.findByEstatusOrderByVigenciaDescOrdenAsc(1));
        r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Niveles consultados");
        return ResponseEntity.ok(r);
    }

    @Transactional
    public ResponseEntity<RestResponse<NivelCuotaMontoEntity>> actualizarNivel(Integer id, Map<String, Object> body) {
        RestResponse<NivelCuotaMontoEntity> r = new RestResponse<>();
        try {
            NivelCuotaMontoEntity n = nivelRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Nivel no encontrado"));
            Object monto = body.get("montoMensual");
            n.setMontoMensual(monto == null ? null : ((Number) monto).doubleValue());
            r.getData().add(nivelRepository.save(n));
            cuotaUsuarioService.sincronizarNiveles(); // los usuarios con ese nivel toman el nuevo monto anual
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Monto actualizado");
        } catch (Exception ex) {
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "No se pudo actualizar el monto");
        }
        return ResponseEntity.ok(r);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<ReglaNivelNegocioEntity>> reglas() {
        RestResponse<ReglaNivelNegocioEntity> r = new RestResponse<>();
        r.getData().addAll(reglaRepository.findByEstatus(1));
        r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Reglas consultadas");
        return ResponseEntity.ok(r);
    }

    @Transactional
    public ResponseEntity<RestResponse<ReglaNivelNegocioEntity>> actualizarRegla(Integer id, Map<String, Object> body) {
        RestResponse<ReglaNivelNegocioEntity> r = new RestResponse<>();
        try {
            ReglaNivelNegocioEntity x = reglaRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Regla no encontrada"));
            if (body.get("nivelRentadoId") != null) {
                x.setNivelRentado(catalogOptionsRepository.findById(((Number) body.get("nivelRentadoId")).intValue()).orElse(x.getNivelRentado()));
            }
            if (body.get("nivelUsuarioId") != null) {
                x.setNivelUsuario(catalogOptionsRepository.findById(((Number) body.get("nivelUsuarioId")).intValue()).orElse(x.getNivelUsuario()));
            }
            r.getData().add(reglaRepository.save(x));
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Regla actualizada");
        } catch (Exception ex) {
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "No se pudo actualizar la regla");
        }
        return ResponseEntity.ok(r);
    }

    // ---------- Internos ----------

    // Con usuario, giro / donde se vende / ocupacion se leen de su ficha.
    private void resolverDesdeUsuario(NegocioDto dto) {
        if (dto.getAguaUsuarioId() == null) return;
        waterUserRepository.findById(dto.getAguaUsuarioId()).ifPresent(u -> datosUsuario.aplicar(dto, u));
    }

    private NegocioCuotaDto calcular(NegocioDto dto) {
        CatalogOptionsEntity giro = dto.getGiroId() == null ? null
                : catalogOptionsRepository.findById(dto.getGiroId()).orElse(null);
        CatalogOptionsEntity grupo = giro == null ? null : giro.getZona();
        return calculadora.calcular(dto.getUsoAgua(), grupo, dto.getTipoOcupacion(),
                dto.getAbreDiario(), dto.getTamano(),
                reglaRepository.findByEstatus(1), nivelRepository.findByEstatusOrderByVigenciaDescOrdenAsc(1));
    }

    // Adeudo del usuario = luz + cargos + mantenimiento (igual que el encabezado de la casa).
    private double adeudoDeUsuario(Integer aguaUsuarioId) {
        try {
            for (com.mx.uvas.watersystem.dto.AdeudoLuzUsuarioDto a : adeudoLuzService.calcularParaUsuarios(List.of(aguaUsuarioId))) {
                if (aguaUsuarioId.equals(a.getAguaUsuarioId())) {
                    return (a.getAdeudoTotal() != null ? a.getAdeudoTotal() : 0d)
                            + (a.getMultaAcumulada() != null ? a.getMultaAcumulada() : 0d)
                            + (a.getMantenimientoPendiente() != null ? a.getMantenimientoPendiente() : 0d);
                }
            }
        } catch (Exception e) {
            log.warn("No se pudo calcular el adeudo del responsable", e);
        }
        return 0d;
    }

    private NegocioDto aDto(UsuarioNegocioEntity e) {
        NegocioDto d = new NegocioDto();
        WaterUserEntity u = e.getWaterUser();
        d.setNegocioId(e.getUsuarioNegocioId());
        d.setNombre(e.getNombre());
        d.setAguaUsuarioId(u == null ? null : u.getAguaUsuarioId());
        d.setUsuarioNo(u == null ? null : u.getNoUsuario());
        d.setUsuarioNombre(u == null ? null : datosUsuario.nombre(u.getPerson()));
        d.setCasaId(e.getCasa() == null ? null : e.getCasa().getCasaId());
        if (e.getCasa() != null) {
            WaterHouseEntity h = e.getCasa();
            d.setCalleNombre(h.getCatCalle() != null ? h.getCatCalle().getNombre() : null);
            d.setCalleId(h.getCatCalle() != null ? h.getCatCalle().getCatalogoOpcionesId() : null);
            d.setCasaNo(h.getCasaNo());
            d.setLado(h.getLado());
            d.setCasaTexto(h.getCasaNo() == null ? "" : h.getCasaNo() + (h.getLado() != null && !h.getLado().isBlank() ? "-" + h.getLado() : ""));
        }
        // Giro, donde se vende y ocupacion: del usuario si lo tiene; si no, del propio local.
        CatalogOptionsEntity giro = u != null ? datosUsuario.giro(u) : e.getGiro();
        d.setGiroNombre(giro == null ? null : giro.getNombre());
        d.setGiroId(giro == null ? null : giro.getCatalogoOpcionesId());
        d.setTieneLocal(u != null ? datosUsuario.tieneLocal(u) : e.getTieneLocal());
        d.setTipoOcupacion(u != null ? datosUsuario.ocupacion(u) : e.getTipoOcupacion());
        // Estado de pago del responsable: rojo si debe, verde si esta al corriente.
        if (u == null) {
            d.setEstadoPago("SIN_USUARIO");
        } else {
            String est = u.getEstatusComite() != null ? u.getEstatusComite().getNombre() : null;
            double adeudo = adeudoDeUsuario(u.getAguaUsuarioId());
            d.setAdeudoResponsable(adeudo);
            d.setEstadoPago(est != null && est.toLowerCase().contains("baja") ? "BAJA" : adeudo > 0 ? "DEBE" : "AL_CORRIENTE");
        }
        d.setUsoAgua(e.getUsoAgua());
        d.setAbreDiario(e.getAbreDiario());
        d.setTamano(e.getTamano());
        d.setLat(e.getLat());
        d.setLng(e.getLng());
        d.setNivelSugeridoId(e.getNivelSugerido() == null ? null : e.getNivelSugerido().getCatalogoOpcionesId());
        d.setNivelAsignadoId(e.getNivelAsignado() == null ? null : e.getNivelAsignado().getCatalogoOpcionesId());
        d.setMontoEspecial(e.getMontoEspecial());
        d.setMotivoAjuste(e.getMotivoAjuste());
        d.setFechaAlta(e.getFechaAlta());
        d.setCuota(cuotaHoy(e, d));
        // Exento o sin servicio: no aplica pago (gris), tenga o no usuario.
        NegocioCuotaDto c = d.getCuota();
        if (c != null
                && (c.isSinServicio() || (c.getMensual() != null && c.getMensual() == 0d))) {
            d.setEstadoPago("NO_APLICA");
        }
        return d;
    }

    // Lo que toca cobrar hoy: ajuste especial (sin apoyo) o la regla con
    // el apoyo calculado en este momento, sin modificar el registro.
    private NegocioCuotaDto cuotaHoy(UsuarioNegocioEntity e, NegocioDto d) {
        NegocioCuotaDto c = calcular(d);
        boolean especial = d.getMontoEspecial() != null
                || (d.getNivelAsignadoId() != null && !d.getNivelAsignadoId().equals(d.getNivelSugeridoId()));
        if (especial && !c.isSinServicio()) {
            c.setCuotaEspecial(true);
            c.setApoyoAplicado(false);
            if (d.getMontoEspecial() != null) {
                c.setMensual(d.getMontoEspecial());
                c.setAnual(d.getMontoEspecial() * 12);
                c.setNivelEspecial(true); // monto fijado a mano: se muestra "Especial", no el nivel sugerido
            } else {
                nivelRepository.findByEstatusOrderByVigenciaDescOrdenAsc(1).stream()
                        .filter(n -> n.getNivel() != null && n.getNivel().getCatalogoOpcionesId().equals(d.getNivelAsignadoId()))
                        .findFirst().ifPresent(n -> {
                            c.setNivelId(n.getNivel().getCatalogoOpcionesId());
                            c.setNivelNombre(n.getNivel().getNombre());
                            c.setNivelOrden(n.getOrden());
                            c.setNivelEspecial(n.getOrden() == null);
                            c.setMensual(n.getMontoMensual());
                            c.setAnual(n.getMontoMensual() == null ? null : n.getMontoMensual() * 12);
                        });
            }
            c.setDetalle("Cuota especial: " + e.getMotivoAjuste());
        }
        return c;
    }
}
