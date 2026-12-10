package com.mx.uvas.watersystem.services.impl;

import com.lowagie.text.DocumentException;
import com.mx.uvas.watersystem.dto.AvisoComiteEntregaRequestDto;
import com.mx.uvas.watersystem.dto.AvisoComiteGenerarRequestDto;
import com.mx.uvas.watersystem.dto.AvisoComiteResultadoRequestDto;
import com.mx.uvas.watersystem.mapping.AvisoComiteMapper;
import com.mx.uvas.watersystem.model.AvisoComiteEntity;
import com.mx.uvas.watersystem.model.PersonEntity;
import com.mx.uvas.watersystem.model.WaterHouseEntity;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import com.mx.uvas.watersystem.repositories.IAvisoComiteRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserRepository;
import com.mx.uvas.watersystem.response.AvisoComiteRestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.enums.EstadoCarta;
import com.mx.uvas.watersystem.utils.CurrentUserService;
import com.mx.uvas.watersystem.utils.ResponseHandler;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

// Orquesta el flujo del "Aviso del Comité" (carta general: revisión de
// usuario, arreglos de toma, etc.): se genera de a uno, con asunto, motivo y
// resolución capturados; NO genera cargo; se puede repetir por usuario; y
// tiene seguimiento (plazo + resultado). Folio propio, consecutivo.
@Service
@AllArgsConstructor
public class AvisoComiteService {

    private final IWaterUserRepository waterUserRepository;
    private final IAvisoComiteRepository avisoComiteRepository;
    private final AvisoComiteMapper avisoComiteMapper;
    private final AvisoComitePdfService avisoComitePdfService;
    private final CurrentUserService currentUserService;

    public record GenerarAvisoComiteResultado(byte[] pdfBytes, boolean generado) {
    }

    @Transactional
    public GenerarAvisoComiteResultado generar(AvisoComiteGenerarRequestDto request) throws IOException, DocumentException {
        if (request.getAguaUsuarioId() == null) {
            return new GenerarAvisoComiteResultado(new byte[0], false);
        }
        Optional<WaterUserEntity> usuarioOpt = waterUserRepository.findById(request.getAguaUsuarioId());
        if (usuarioOpt.isEmpty()) {
            return new GenerarAvisoComiteResultado(new byte[0], false);
        }
        WaterUserEntity usuario = usuarioOpt.get();

        Integer folio = Optional.ofNullable(avisoComiteRepository.findMaxFolio()).orElse(0) + 1;
        WaterHouseEntity casa = usuario.getWaterHouse();
        String casaNoTexto = buildCasaNoTexto(casa);
        String domicilioToma = buildDomicilio(usuario);
        String nombreConNumero = usuario.getNoUsuario() + " - " + buildNombreCompleto(usuario.getPerson());
        String asunto = request.getAsunto() != null && !request.getAsunto().isBlank()
                ? request.getAsunto().trim() : "Revisión de usuario";

        CartaComiteDatos carta = new CartaComiteDatos(folio, nombreConNumero, casaNoTexto, domicilioToma,
                asunto, request.getMotivo(), request.getResolucion(), request.getFechaLimite());

        byte[] pdf = avisoComitePdfService.generarLote(List.of(carta));

        AvisoComiteEntity entidad = AvisoComiteEntity.builder()
                .folioNotificacion(folio)
                .nombreUsuarioTitular(buildNombreCompleto(usuario.getPerson()))
                .noCasa(casa != null ? casa.getCasaNo() : null)
                .noCasaTexto(casaNoTexto)
                .domicilioToma(domicilioToma)
                .asunto(asunto)
                .motivo(request.getMotivo() != null ? request.getMotivo().trim() : null)
                .resolucion(request.getResolucion() != null ? request.getResolucion().trim() : null)
                .fechaLimite(request.getFechaLimite())
                .estatus(1)
                .userIdAdd(currentUserService.getCurrentUserId())
                .dateAdd(LocalDateTime.now())
                .waterUser(usuario)
                .build();
        avisoComiteRepository.save(entidad);

        return new GenerarAvisoComiteResultado(pdf, true);
    }

    // Reimprime un aviso ya generado (mismo folio y mismos datos capturados).
    @Transactional(readOnly = true)
    public byte[] reimprimir(Integer avisoComiteId) throws IOException, DocumentException {
        Optional<AvisoComiteEntity> avisoOpt = avisoComiteRepository.findById(avisoComiteId);
        if (avisoOpt.isEmpty()) {
            return null;
        }
        AvisoComiteEntity a = avisoOpt.get();
        String nombre = (a.getWaterUser() != null && a.getWaterUser().getNoUsuario() != null
                ? a.getWaterUser().getNoUsuario() + " - " : "") + nullToEmpty(a.getNombreUsuarioTitular());
        String casa = a.getNoCasaTexto() != null && !a.getNoCasaTexto().isBlank() ? a.getNoCasaTexto()
                : (a.getNoCasa() != null ? String.valueOf(a.getNoCasa()) : "");
        CartaComiteDatos carta = new CartaComiteDatos(a.getFolioNotificacion(), nombre, casa, a.getDomicilioToma(),
                a.getAsunto(), a.getMotivo(), a.getResolucion(), a.getFechaLimite());
        return avisoComitePdfService.generarLote(List.of(carta));
    }

    // Trae activos Y cancelados -- el frontend los distingue con el campo
    // "cancelado" del DTO y los oculta por default, mismo patrón que el
    // resto de avisos.
    @Transactional(readOnly = true)
    public ResponseEntity<AvisoComiteRestResponse> historial() {
        AvisoComiteRestResponse response = new AvisoComiteRestResponse();
        try {
            List<AvisoComiteEntity> avisos = avisoComiteRepository.findByEstatusInOrderByFolioNotificacionDesc(List.of(1, 0));
            response.setData(avisos.stream().map(avisoComiteMapper::entityToDto).toList());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Historial encontrado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar el historial", e);
        }
    }

    // Historial completo (activos + cancelados) de un usuario específico --
    // para el acordeón "Cartas generadas" en su ficha (details-user).
    @Transactional(readOnly = true)
    public ResponseEntity<AvisoComiteRestResponse> porUsuario(Integer aguaUsuarioId) {
        AvisoComiteRestResponse response = new AvisoComiteRestResponse();
        try {
            List<AvisoComiteEntity> avisos = avisoComiteRepository
                    .findByWaterUser_AguaUsuarioIdAndEstatusInOrderByFolioNotificacionDesc(aguaUsuarioId, List.of(1, 0));
            response.setData(avisos.stream().map(avisoComiteMapper::entityToDto).toList());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Avisos encontrados");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar los avisos del usuario", e);
        }
    }

    @Transactional
    public ResponseEntity<AvisoComiteRestResponse> marcarEntregada(Integer avisoComiteId, AvisoComiteEntregaRequestDto request) {
        AvisoComiteRestResponse response = new AvisoComiteRestResponse();
        try {
            Optional<AvisoComiteEntity> avisoOpt = avisoComiteRepository.findById(avisoComiteId);
            if (avisoOpt.isEmpty()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Aviso no encontrado");
                return ResponseEntity.badRequest().body(response);
            }
            AvisoComiteEntity aviso = avisoOpt.get();
            aviso.setFechaEntrega(request.getFechaEntrega() != null ? request.getFechaEntrega() : LocalDateTime.now());
            aviso.setTipoEntrega(request.getTipoEntrega());
            aviso.setNombreReceptor(request.getNombreReceptor());
            aviso.setParentescoReceptor(request.getParentescoReceptor());
            aviso.setNombreNotificador(request.getNombreNotificador());
            aviso.setNombreTestigo1(request.getNombreTestigo1());
            aviso.setNombreTestigo2(request.getNombreTestigo2());
            aviso.setComentarioEntrega(request.getComentarioEntrega());
            avisoComiteRepository.save(aviso);

            response.setData(List.of(avisoComiteMapper.entityToDto(aviso)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Entrega registrada");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al registrar la entrega", e);
        }
    }

    // Seguimiento: marca si el usuario cumplió lo indicado, no cumplió (procede
    // corte o lo que aplique) u otro. Se puede corregir (sobrescribe).
    @Transactional
    public ResponseEntity<AvisoComiteRestResponse> registrarResultado(Integer avisoComiteId, AvisoComiteResultadoRequestDto request) {
        AvisoComiteRestResponse response = new AvisoComiteRestResponse();
        try {
            Optional<AvisoComiteEntity> avisoOpt = avisoComiteRepository.findById(avisoComiteId);
            if (avisoOpt.isEmpty()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Aviso no encontrado");
                return ResponseEntity.badRequest().body(response);
            }
            String resultado = request != null && request.getResultado() != null ? request.getResultado().trim().toUpperCase() : "";
            if (!List.of("CUMPLIO", "NO_CUMPLIO", "OTRO").contains(resultado)) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Resultado no válido");
                return ResponseEntity.badRequest().body(response);
            }
            AvisoComiteEntity aviso = avisoOpt.get();
            aviso.setResultado(resultado);
            aviso.setFechaResultado(LocalDateTime.now());
            String comentario = request.getComentario();
            aviso.setComentarioResultado(comentario != null && !comentario.isBlank() ? comentario.trim() : null);
            aviso.setUserIdResultado(currentUserService.getCurrentUserId());
            avisoComiteRepository.save(aviso);

            response.setData(List.of(avisoComiteMapper.entityToDto(aviso)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Resultado registrado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al registrar el resultado", e);
        }
    }

    @Transactional
    public ResponseEntity<AvisoComiteRestResponse> cancelar(Integer avisoComiteId) {
        AvisoComiteRestResponse response = new AvisoComiteRestResponse();
        try {
            Optional<AvisoComiteEntity> avisoOpt = avisoComiteRepository.findById(avisoComiteId);
            if (avisoOpt.isEmpty()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Aviso no encontrado");
                return ResponseEntity.badRequest().body(response);
            }
            AvisoComiteEntity aviso = avisoOpt.get();
            aviso.setEstadoCarta(EstadoCarta.CANCELADA); // estatus no se toca
            aviso.setUserIdCancela(currentUserService.getCurrentUserId());
            aviso.setDateCancela(LocalDateTime.now());
            avisoComiteRepository.save(aviso);

            response.setData(List.of(avisoComiteMapper.entityToDto(aviso)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Aviso cancelado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al cancelar el aviso", e);
        }
    }

    @Transactional
    public ResponseEntity<AvisoComiteRestResponse> reactivar(Integer avisoComiteId) {
        AvisoComiteRestResponse response = new AvisoComiteRestResponse();
        try {
            Optional<AvisoComiteEntity> avisoOpt = avisoComiteRepository.findById(avisoComiteId);
            if (avisoOpt.isEmpty()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Aviso no encontrado");
                return ResponseEntity.badRequest().body(response);
            }
            AvisoComiteEntity aviso = avisoOpt.get();
            aviso.setEstadoCarta(null);
            aviso.recalcularEstado();
            aviso.setUserIdCancela(null);
            aviso.setDateCancela(null);
            avisoComiteRepository.save(aviso);

            response.setData(List.of(avisoComiteMapper.entityToDto(aviso)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Aviso reactivado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al reactivar el aviso", e);
        }
    }

    private String buildCasaNoTexto(WaterHouseEntity casa) {
        if (casa == null || casa.getCasaNo() == null) {
            return "";
        }
        String lado = casa.getLado();
        return lado != null && !lado.isBlank() ? casa.getCasaNo() + "-" + lado : String.valueOf(casa.getCasaNo());
    }

    private String buildDomicilio(WaterUserEntity user) {
        if (user.getAddress() != null && user.getAddress().getCalle() != null && !user.getAddress().getCalle().isBlank()) {
            String numero = user.getAddress().getNumero();
            return user.getAddress().getCalle() + (numero != null && !numero.isBlank() ? " #" + numero : "");
        }
        WaterHouseEntity casa = user.getWaterHouse();
        if (casa != null) {
            String calle = casa.getCatCalle() != null ? casa.getCatCalle().getNombre() : "";
            String casaNo = casa.getCasaNo() != null ? " #" + casa.getCasaNo() : "";
            return (calle + casaNo).trim();
        }
        return "";
    }

    private String buildNombreCompleto(PersonEntity person) {
        if (person == null) return "";
        return String.join(" ",
                        nullToEmpty(person.getNombre()), nullToEmpty(person.getNombre2()),
                        nullToEmpty(person.getApp()), nullToEmpty(person.getApm()))
                .replaceAll("\\s+", " ").trim();
    }

    private String nullToEmpty(String valor) {
        return valor != null ? valor : "";
    }
}
