package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.*;
import com.mx.uvas.watersystem.model.*;
import com.mx.uvas.watersystem.repositories.*;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.CurrentUserService;
import com.mx.uvas.watersystem.utils.RestResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

// Avisos generales (un mismo comunicado para todos los usuarios) con su
// soporte: fotos de las hojas de firma y el registro, por usuario, de quién
// ya se enteró (fecha, hoja y renglón). "estatus" nunca se modifica.
@Service
@Slf4j
public class AvisoGeneralService {

    private final IAvisoGeneralRepository avisoRepository;
    private final IAvisoGeneralFotoRepository fotoRepository;
    private final IAvisoGeneralEnteradoRepository enteradoRepository;
    private final IWaterUserRepository waterUserRepository;
    private final CurrentUserService currentUserService;
    private final Path uploadsRoot;

    public AvisoGeneralService(IAvisoGeneralRepository avisoRepository,
                               IAvisoGeneralFotoRepository fotoRepository,
                               IAvisoGeneralEnteradoRepository enteradoRepository,
                               IWaterUserRepository waterUserRepository,
                               CurrentUserService currentUserService,
                               @Value("${app.uploads.dir}") String uploadsDir) {
        this.avisoRepository = avisoRepository;
        this.fotoRepository = fotoRepository;
        this.enteradoRepository = enteradoRepository;
        this.waterUserRepository = waterUserRepository;
        this.currentUserService = currentUserService;
        this.uploadsRoot = Path.of(uploadsDir, "avisos-generales");
    }

    public record ArchivoFoto(Resource resource, MediaType contentType) { }

    // ---------------------------------------------------------------- avisos

    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<AvisoGeneralDto>> listar() {
        RestResponse<AvisoGeneralDto> r = new RestResponse<>();
        try {
            List<WaterUserEntity> universo = usuariosActivos();
            java.util.Set<Integer> idsUniverso = universo.stream().map(WaterUserEntity::getAguaUsuarioId).collect(Collectors.toSet());
            long totalUsuarios = universo.size();
            List<AvisoGeneralDto> lista = avisoRepository.findByEstatusOrderByFechaEmisionDescAvisoGeneralIdDesc(1).stream().map(a -> {
                AvisoGeneralDto d = aDto(a);
                // Solo cuentan los enterados que están dentro del universo (sin bajas ni cortes).
                d.setTotalEnterados(enteradoRepository.findByAvisoGeneral_AvisoGeneralId(a.getAvisoGeneralId()).stream()
                        .filter(e -> "REGISTRADO".equals(e.getEstado()) && e.getWaterUser() != null
                                && idsUniverso.contains(e.getWaterUser().getAguaUsuarioId()))
                        .count());
                d.setTotalUsuarios(totalUsuarios);
                d.setTotalFotos((long) fotoRepository
                        .findByAvisoGeneral_AvisoGeneralIdAndEstatusOrderByHojaNoAscFotoIdAsc(a.getAvisoGeneralId(), 1).size());
                return d;
            }).toList();
            r.setData(lista);
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Avisos encontrados");
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            return error(r, "Error al consultar los avisos generales", e);
        }
    }

    @Transactional
    public ResponseEntity<RestResponse<AvisoGeneralDto>> crear(AvisoGeneralRequestDto req) {
        RestResponse<AvisoGeneralDto> r = new RestResponse<>();
        try {
            if (req == null || req.getTitulo() == null || req.getTitulo().isBlank()) {
                return malo(r, "Indica el título del aviso");
            }
            AvisoGeneralEntity a = AvisoGeneralEntity.builder()
                    .titulo(req.getTitulo().trim())
                    .asunto(limpio(req.getAsunto()))
                    .texto(limpio(req.getTexto()))
                    .fechaEmision(req.getFechaEmision() != null ? req.getFechaEmision() : LocalDate.now())
                    .estado("ACTIVO")
                    .userIdAdd(currentUserService.getCurrentUserId())
                    .dateAdd(ahora())
                    .build();
            r.setData(List.of(aDto(avisoRepository.save(a))));
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Aviso creado");
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            return error(r, "Error al crear el aviso", e);
        }
    }

    @Transactional
    public ResponseEntity<RestResponse<AvisoGeneralDto>> actualizar(Integer id, AvisoGeneralRequestDto req) {
        RestResponse<AvisoGeneralDto> r = new RestResponse<>();
        try {
            Optional<AvisoGeneralEntity> opt = avisoRepository.findById(id);
            if (opt.isEmpty()) return noEncontrado(r, "Aviso no encontrado");
            if (req == null || req.getTitulo() == null || req.getTitulo().isBlank()) {
                return malo(r, "Indica el título del aviso");
            }
            AvisoGeneralEntity a = opt.get();
            a.setTitulo(req.getTitulo().trim());
            a.setAsunto(limpio(req.getAsunto()));
            a.setTexto(limpio(req.getTexto()));
            if (req.getFechaEmision() != null) a.setFechaEmision(req.getFechaEmision());
            if (req.getEstado() != null && ("ACTIVO".equals(req.getEstado()) || "CERRADO".equals(req.getEstado()))) {
                a.setEstado(req.getEstado());
            }
            a.setUserIdUpdate(currentUserService.getCurrentUserId());
            a.setDateUpdate(ahora());
            r.setData(List.of(aDto(avisoRepository.save(a))));
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Aviso actualizado");
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            return error(r, "Error al actualizar el aviso", e);
        }
    }

    // ----------------------------------------------------------------- fotos

    @Transactional
    public ResponseEntity<RestResponse<AvisoGeneralFotoDto>> subirFoto(Integer avisoId, MultipartFile archivo, Integer hojaNo) {
        RestResponse<AvisoGeneralFotoDto> r = new RestResponse<>();
        try {
            if (archivo == null || archivo.isEmpty()) return malo(r, "No se recibió ningún archivo");
            String contentType = archivo.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) return malo(r, "Solo se aceptan imágenes");
            Optional<AvisoGeneralEntity> opt = avisoRepository.findById(avisoId);
            if (opt.isEmpty()) return noEncontrado(r, "Aviso no encontrado");

            Path carpeta = uploadsRoot.resolve(String.valueOf(avisoId));
            Files.createDirectories(carpeta);
            String original = archivo.getOriginalFilename() != null ? archivo.getOriginalFilename() : "hoja";
            int punto = original.lastIndexOf('.');
            String nombreArchivo = UUID.randomUUID() + (punto >= 0 ? original.substring(punto) : "");
            archivo.transferTo(carpeta.resolve(nombreArchivo));

            AvisoGeneralFotoEntity foto = fotoRepository.save(AvisoGeneralFotoEntity.builder()
                    .nombreArchivo(nombreArchivo).nombreOriginal(original).contentType(contentType)
                    .hojaNo(hojaNo).estatus(1).dateAdd(ahora()).avisoGeneral(opt.get()).build());
            r.setData(List.of(aDto(foto)));
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Hoja subida correctamente");
            return ResponseEntity.ok(r);
        } catch (IOException e) {
            return error(r, "No se pudo guardar el archivo en el servidor", e);
        } catch (Exception e) {
            return error(r, "Error al subir la hoja", e);
        }
    }

    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<AvisoGeneralFotoDto>> listarFotos(Integer avisoId) {
        RestResponse<AvisoGeneralFotoDto> r = new RestResponse<>();
        try {
            r.setData(fotoRepository.findByAvisoGeneral_AvisoGeneralIdAndEstatusOrderByHojaNoAscFotoIdAsc(avisoId, 1)
                    .stream().map(this::aDto).toList());
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Hojas encontradas");
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            return error(r, "Error al consultar las hojas", e);
        }
    }

    @Transactional
    public ResponseEntity<RestResponse<AvisoGeneralFotoDto>> cambiarHoja(Integer fotoId, Integer hojaNo) {
        RestResponse<AvisoGeneralFotoDto> r = new RestResponse<>();
        try {
            Optional<AvisoGeneralFotoEntity> opt = fotoRepository.findById(fotoId);
            if (opt.isEmpty()) return noEncontrado(r, "Foto no encontrada");
            AvisoGeneralFotoEntity f = opt.get();
            f.setHojaNo(hojaNo);
            r.setData(List.of(aDto(fotoRepository.save(f))));
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Número de hoja actualizado");
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            return error(r, "Error al actualizar la hoja", e);
        }
    }

    @Transactional
    public ResponseEntity<RestResponse<AvisoGeneralFotoDto>> eliminarFoto(Integer fotoId) {
        RestResponse<AvisoGeneralFotoDto> r = new RestResponse<>();
        try {
            Optional<AvisoGeneralFotoEntity> opt = fotoRepository.findById(fotoId);
            if (opt.isEmpty()) return noEncontrado(r, "Foto no encontrada");
            AvisoGeneralFotoEntity f = opt.get();
            try {
                Files.deleteIfExists(rutaFoto(f));
            } catch (IOException e) {
                log.warn("No se pudo borrar el archivo de la foto {}: {}", fotoId, e.getMessage());
            }
            fotoRepository.delete(f);
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Hoja eliminada");
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            return error(r, "Error al eliminar la hoja", e);
        }
    }

    @Transactional(readOnly = true)
    public ArchivoFoto obtenerArchivo(Integer fotoId) {
        Optional<AvisoGeneralFotoEntity> opt = fotoRepository.findById(fotoId);
        if (opt.isEmpty()) return null;
        AvisoGeneralFotoEntity f = opt.get();
        Path p = rutaFoto(f);
        if (!Files.exists(p)) return null;
        MediaType tipo;
        try {
            tipo = MediaType.parseMediaType(f.getContentType() != null ? f.getContentType() : "application/octet-stream");
        } catch (Exception e) {
            tipo = MediaType.APPLICATION_OCTET_STREAM;
        }
        return new ArchivoFoto(new FileSystemResource(p), tipo);
    }

    // -------------------------------------------------------------- enterados

    // Todos los usuarios activos con su estado de enterado para este aviso.
    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<AvisoGeneralEnteradoDto>> estadoUsuarios(Integer avisoId) {
        RestResponse<AvisoGeneralEnteradoDto> r = new RestResponse<>();
        try {
            Optional<AvisoGeneralEntity> opt = avisoRepository.findById(avisoId);
            if (opt.isEmpty()) return noEncontrado(r, "Aviso no encontrado");
            AvisoGeneralEntity aviso = opt.get();
            Map<Integer, AvisoGeneralEnteradoEntity> porUsuario = enteradoRepository
                    .findByAvisoGeneral_AvisoGeneralId(avisoId).stream()
                    .collect(Collectors.toMap(e -> e.getWaterUser().getAguaUsuarioId(), e -> e, (a, b) -> a));
            List<AvisoGeneralEnteradoDto> lista = new ArrayList<>();
            for (WaterUserEntity u : usuariosActivos()) {
                lista.add(aDto(aviso, u, porUsuario.get(u.getAguaUsuarioId())));
            }
            r.setData(lista);
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Usuarios encontrados");
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            return error(r, "Error al consultar los enterados", e);
        }
    }

    // Registra (o corrige/reactiva) el enterado de un usuario.
    @Transactional
    public ResponseEntity<RestResponse<AvisoGeneralEnteradoDto>> registrarEnterado(Integer avisoId, AvisoGeneralEnteradoRequestDto req) {
        RestResponse<AvisoGeneralEnteradoDto> r = new RestResponse<>();
        try {
            Optional<AvisoGeneralEntity> opt = avisoRepository.findById(avisoId);
            if (opt.isEmpty()) return noEncontrado(r, "Aviso no encontrado");
            AvisoGeneralEntity aviso = opt.get();
            if ("CERRADO".equals(aviso.getEstado())) return malo(r, "El aviso está cerrado: reábrelo para registrar más enterados");
            if (req == null) return malo(r, "Faltan datos");

            WaterUserEntity usuario = null;
            if (req.getAguaUsuarioId() != null) {
                usuario = waterUserRepository.findById(req.getAguaUsuarioId()).orElse(null);
            } else if (req.getNoUsuario() != null) {
                usuario = waterUserRepository.findByNoUsuario(req.getNoUsuario());
            }
            if (usuario == null) return malo(r, "No se encontró el usuario");

            AvisoGeneralEnteradoEntity e = enteradoRepository
                    .findByAvisoGeneral_AvisoGeneralIdAndWaterUser_AguaUsuarioId(avisoId, usuario.getAguaUsuarioId())
                    .orElse(null);
            if (e == null) {
                e = AvisoGeneralEnteradoEntity.builder().avisoGeneral(aviso).waterUser(usuario)
                        .userIdAdd(currentUserService.getCurrentUserId()).dateAdd(ahora()).build();
            }
            e.setFechaEnterado(req.getFechaEnterado() != null ? req.getFechaEnterado() : LocalDate.now());
            e.setHojaNo(req.getHojaNo());
            e.setRenglonNo(req.getRenglonNo());
            e.setMedio(req.getMedio() != null && !req.getMedio().isBlank() ? req.getMedio() : "HOJA_FIRMA");
            e.setComentario(limpio(req.getComentario()));
            e.setFolioRecibo(req.getFolioRecibo());
            e.setEstado("REGISTRADO");
            e.setMotivoAnulacion(null);
            e = enteradoRepository.save(e);

            r.setData(List.of(aDto(aviso, usuario, e)));
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Enterado registrado");
            return ResponseEntity.ok(r);
        } catch (Exception ex) {
            return error(r, "Error al registrar el enterado", ex);
        }
    }

    @Transactional
    public ResponseEntity<RestResponse<AvisoGeneralEnteradoDto>> anularEnterado(Integer enteradoId, String motivo) {
        RestResponse<AvisoGeneralEnteradoDto> r = new RestResponse<>();
        try {
            Optional<AvisoGeneralEnteradoEntity> opt = enteradoRepository.findById(enteradoId);
            if (opt.isEmpty()) return noEncontrado(r, "Registro no encontrado");
            AvisoGeneralEnteradoEntity e = opt.get();
            e.setEstado("ANULADO");
            e.setMotivoAnulacion(limpio(motivo));
            e = enteradoRepository.save(e);
            r.setData(List.of(aDto(e.getAvisoGeneral(), e.getWaterUser(), e)));
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Enterado anulado");
            return ResponseEntity.ok(r);
        } catch (Exception ex) {
            return error(r, "Error al anular el enterado", ex);
        }
    }

    // Para la ficha de un usuario: todos los avisos y si ya se enteró.
    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<AvisoGeneralEnteradoDto>> porUsuario(Integer aguaUsuarioId) {
        RestResponse<AvisoGeneralEnteradoDto> r = new RestResponse<>();
        try {
            Optional<WaterUserEntity> uo = waterUserRepository.findById(aguaUsuarioId);
            if (uo.isEmpty()) return noEncontrado(r, "Usuario no encontrado");
            WaterUserEntity usuario = uo.get();
            Map<Integer, AvisoGeneralEnteradoEntity> porAviso = enteradoRepository.findByWaterUser_AguaUsuarioId(aguaUsuarioId).stream()
                    .collect(Collectors.toMap(e -> e.getAvisoGeneral().getAvisoGeneralId(), e -> e, (a, b) -> a));
            List<AvisoGeneralEnteradoDto> lista = avisoRepository.findByEstatusOrderByFechaEmisionDescAvisoGeneralIdDesc(1).stream()
                    .map(a -> aDto(a, usuario, porAviso.get(a.getAvisoGeneralId()))).toList();
            r.setData(lista);
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Avisos encontrados");
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            return error(r, "Error al consultar los avisos del usuario", e);
        }
    }

    // ---------------------------------------------------------------- helpers

    // Universo de usuarios a los que aplica un aviso general: activos (estatus 1)
    // y SIN estatus de Comité de baja o corte (si piden reconexión, se activan
    // y entran de nuevo al universo).
    private List<WaterUserEntity> usuariosActivos() {
        return waterUserRepository.findAllActiveWithHouse().stream()
                .filter(u -> u.getNoUsuario() != null && u.getNoUsuario() != 0)
                .filter(u -> !esBajaOCorte(u))
                .sorted(Comparator.comparing(WaterUserEntity::getNoUsuario))
                .toList();
    }

    private boolean esBajaOCorte(WaterUserEntity u) {
        if (u.getEstatusComite() == null) return false;
        if (Integer.valueOf(102).equals(u.getEstatusComite().getCatalogoOpcionesId())) return true; // dado de baja
        String n = u.getEstatusComite().getNombre();
        return n != null && (n.toLowerCase().contains("corte") || n.toLowerCase().contains("baja"));
    }

    private Path rutaFoto(AvisoGeneralFotoEntity f) {
        return uploadsRoot.resolve(String.valueOf(f.getAvisoGeneral().getAvisoGeneralId())).resolve(f.getNombreArchivo());
    }

    private AvisoGeneralDto aDto(AvisoGeneralEntity a) {
        AvisoGeneralDto d = new AvisoGeneralDto();
        d.setAvisoGeneralId(a.getAvisoGeneralId());
        d.setTitulo(a.getTitulo());
        d.setAsunto(a.getAsunto());
        d.setTexto(a.getTexto());
        d.setFechaEmision(a.getFechaEmision());
        d.setEstado(a.getEstado());
        return d;
    }

    private AvisoGeneralFotoDto aDto(AvisoGeneralFotoEntity f) {
        AvisoGeneralFotoDto d = new AvisoGeneralFotoDto();
        d.setFotoId(f.getFotoId());
        d.setHojaNo(f.getHojaNo());
        d.setNombreOriginal(f.getNombreOriginal());
        d.setContentType(f.getContentType());
        d.setDateAdd(f.getDateAdd());
        return d;
    }

    private AvisoGeneralEnteradoDto aDto(AvisoGeneralEntity a, WaterUserEntity u, AvisoGeneralEnteradoEntity e) {
        AvisoGeneralEnteradoDto d = new AvisoGeneralEnteradoDto();
        d.setAguaUsuarioId(u.getAguaUsuarioId());
        d.setNoUsuario(u.getNoUsuario());
        d.setNombre(nombre(u.getPerson()));
        d.setEstatusComite(u.getEstatusComite() != null ? u.getEstatusComite().getNombre() : null);
        d.setCasaNoTexto(com.mx.uvas.watersystem.utils.CasaCalleHelper.casaTexto(u));
        d.setCalleNombre(com.mx.uvas.watersystem.utils.CasaCalleHelper.calle(u));
        d.setAvisoGeneralId(a.getAvisoGeneralId());
        d.setTituloAviso(a.getTitulo());
        d.setAsuntoAviso(a.getAsunto());
        boolean vigente = e != null && "REGISTRADO".equals(e.getEstado());
        d.setEnterado(vigente);
        if (e != null) {
            d.setEnteradoId(e.getEnteradoId());
            d.setFechaEnterado(e.getFechaEnterado());
            d.setHojaNo(e.getHojaNo());
            d.setRenglonNo(e.getRenglonNo());
            d.setMedio(e.getMedio());
            d.setComentario(e.getComentario());
            d.setFolioRecibo(e.getFolioRecibo());
            d.setEstado(e.getEstado());
            d.setMotivoAnulacion(e.getMotivoAnulacion());
        }
        return d;
    }

    private String nombre(PersonEntity p) {
        if (p == null) return "";
        return java.util.stream.Stream.of(p.getNombre(), p.getNombre2(), p.getApp(), p.getApm())
                .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(" "));
    }

    private String limpio(String s) {
        return s != null && !s.isBlank() ? s.trim() : null;
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    private <T> ResponseEntity<RestResponse<T>> error(RestResponse<T> r, String msg, Exception e) {
        log.error(msg, e);
        r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, msg);
        return new ResponseEntity<>(r, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    private <T> ResponseEntity<RestResponse<T>> malo(RestResponse<T> r, String msg) {
        r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, msg);
        return new ResponseEntity<>(r, HttpStatus.BAD_REQUEST);
    }

    private <T> ResponseEntity<RestResponse<T>> noEncontrado(RestResponse<T> r, String msg) {
        r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, msg);
        return new ResponseEntity<>(r, HttpStatus.NOT_FOUND);
    }
}
