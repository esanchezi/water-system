package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.LecturaMedidorDto;
import com.mx.uvas.watersystem.dto.MedidorUsuarioDto;
import com.mx.uvas.watersystem.model.AvisoMedidorEntity;
import com.mx.uvas.watersystem.repositories.IAvisoMedidorRepository;
import com.mx.uvas.watersystem.response.MedidorUsuarioRestResponse;
import com.mx.uvas.watersystem.model.LecturaMedidorEntity;
import com.mx.uvas.watersystem.model.PersonEntity;
import com.mx.uvas.watersystem.model.WaterHouseEntity;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import com.mx.uvas.watersystem.repositories.ILecturaMedidorRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserRepository;
import com.mx.uvas.watersystem.response.LecturaMedidorRestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.CurrentUserService;
import com.mx.uvas.watersystem.utils.ResponseHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.Optional;
import java.util.UUID;

// Captura de lecturas de medidor con foto y fecha. La foto se guarda en
// disco (app.uploads.dir/lecturas-medidor/{id}/), no en la base de datos.
@Transactional
@Service
@Slf4j
public class LecturaMedidorService {

    public record ArchivoFoto(Resource resource, MediaType contentType) {
    }

    private final ILecturaMedidorRepository lecturaRepository;
    private final IWaterUserRepository waterUserRepository;
    private final IAvisoMedidorRepository avisoMedidorRepository;
    private final CurrentUserService currentUserService;
    private final Path uploadsRoot;

    public LecturaMedidorService(ILecturaMedidorRepository lecturaRepository,
                                 IWaterUserRepository waterUserRepository,
                                 IAvisoMedidorRepository avisoMedidorRepository,
                                 CurrentUserService currentUserService,
                                 @Value("${app.uploads.dir}") String uploadsDir) {
        this.lecturaRepository = lecturaRepository;
        this.waterUserRepository = waterUserRepository;
        this.avisoMedidorRepository = avisoMedidorRepository;
        this.currentUserService = currentUserService;
        this.uploadsRoot = Path.of(uploadsDir, "lecturas-medidor");
    }

    public ResponseEntity<LecturaMedidorRestResponse> crear(Integer aguaUsuarioId, LocalDate fechaLectura, String lectura,
                                                            String noSerieMedidor, String observaciones, MultipartFile foto) {
        LecturaMedidorRestResponse response = new LecturaMedidorRestResponse();
        try {
            String error = validar(aguaUsuarioId, fechaLectura, lectura, foto);
            if (error != null) {
                return ResponseHandler.handleBadRequest(response, error);
            }
            Optional<WaterUserEntity> usuarioOpt = waterUserRepository.findById(aguaUsuarioId);
            if (usuarioOpt.isEmpty()) {
                return ResponseHandler.handleNotFoundException(response, "Usuario no encontrado con id: " + aguaUsuarioId);
            }
            LecturaMedidorEntity entidad = LecturaMedidorEntity.builder()
                    .waterUser(usuarioOpt.get())
                    .fechaLectura(fechaLectura)
                    .lectura(lectura.trim())
                    .noSerieMedidor(vacioANull(noSerieMedidor) != null ? vacioANull(noSerieMedidor) : serieDelAviso(aguaUsuarioId))
                    .observaciones(vacioANull(observaciones))
                    .estatus(1)
                    .userIdAdd(currentUserService.getCurrentUserId())
                    .dateAdd(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                    .build();
            LecturaMedidorEntity guardada = lecturaRepository.save(entidad);
            if (foto != null && !foto.isEmpty()) {
                guardarFoto(guardada, foto);
                guardada = lecturaRepository.save(guardada);
            }
            response.setData(enriquecer(List.of(guardada)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Lectura registrada");
            return ResponseEntity.ok(response);
        } catch (IOException e) {
            return ResponseHandler.handleInternalServerError(response, "No se pudo guardar la foto en el servidor", e);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al registrar la lectura", e);
        }
    }

    // La foto es opcional al editar: si no se manda, se conserva la actual.
    public ResponseEntity<LecturaMedidorRestResponse> actualizar(Integer lecturaMedidorId, LocalDate fechaLectura, String lectura,
                                                                 String noSerieMedidor, String observaciones, MultipartFile foto) {
        LecturaMedidorRestResponse response = new LecturaMedidorRestResponse();
        try {
            Optional<LecturaMedidorEntity> opt = lecturaRepository.findById(lecturaMedidorId);
            if (opt.isEmpty() || (opt.get().getEstatus() != null && opt.get().getEstatus() == 0)) {
                return ResponseHandler.handleNotFoundException(response, "Lectura no encontrada con id: " + lecturaMedidorId);
            }
            LecturaMedidorEntity e = opt.get();
            String error = validar(e.getWaterUser().getAguaUsuarioId(), fechaLectura, lectura, foto);
            if (error != null) {
                return ResponseHandler.handleBadRequest(response, error);
            }
            e.setFechaLectura(fechaLectura);
            e.setLectura(lectura.trim());
            e.setNoSerieMedidor(vacioANull(noSerieMedidor));
            e.setObservaciones(vacioANull(observaciones));
            e.setUserIdUpdate(currentUserService.getCurrentUserId());
            e.setDateUpdate(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
            if (foto != null && !foto.isEmpty()) {
                borrarArchivo(e);
                guardarFoto(e, foto);
            }
            LecturaMedidorEntity guardada = lecturaRepository.save(e);
            response.setData(enriquecer(List.of(guardada)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Lectura actualizada");
            return ResponseEntity.ok(response);
        } catch (IOException e) {
            return ResponseHandler.handleInternalServerError(response, "No se pudo guardar la foto en el servidor", e);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al actualizar la lectura", e);
        }
    }

    // Agrega o reemplaza SOLO la foto de una lectura, en cualquier momento.
    public ResponseEntity<LecturaMedidorRestResponse> guardarFoto(Integer lecturaMedidorId, MultipartFile foto) {
        LecturaMedidorRestResponse response = new LecturaMedidorRestResponse();
        try {
            if (foto == null || foto.isEmpty()) {
                return ResponseHandler.handleBadRequest(response, "No se recibió ningún archivo");
            }
            String ct = foto.getContentType();
            if (ct == null || !ct.startsWith("image/")) {
                return ResponseHandler.handleBadRequest(response, "Solo se aceptan imágenes");
            }
            Optional<LecturaMedidorEntity> opt = lecturaRepository.findById(lecturaMedidorId);
            if (opt.isEmpty() || (opt.get().getEstatus() != null && opt.get().getEstatus() == 0)) {
                return ResponseHandler.handleNotFoundException(response, "Lectura no encontrada con id: " + lecturaMedidorId);
            }
            LecturaMedidorEntity e = opt.get();
            borrarArchivo(e);
            guardarFoto(e, foto);
            e.setUserIdUpdate(currentUserService.getCurrentUserId());
            e.setDateUpdate(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
            LecturaMedidorEntity guardada = lecturaRepository.save(e);
            response.setData(enriquecer(List.of(guardada)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Foto guardada");
            return ResponseEntity.ok(response);
        } catch (IOException ex) {
            return ResponseHandler.handleInternalServerError(response, "No se pudo guardar la foto en el servidor", ex);
        } catch (Exception ex) {
            return ResponseHandler.handleInternalServerError(response, "Error al guardar la foto", ex);
        }
    }

    // Eliminación lógica; la foto se borra del disco.
    public ResponseEntity<LecturaMedidorRestResponse> eliminar(Integer lecturaMedidorId) {
        LecturaMedidorRestResponse response = new LecturaMedidorRestResponse();
        try {
            Optional<LecturaMedidorEntity> opt = lecturaRepository.findById(lecturaMedidorId);
            if (opt.isEmpty()) {
                return ResponseHandler.handleNotFoundException(response, "Lectura no encontrada con id: " + lecturaMedidorId);
            }
            LecturaMedidorEntity e = opt.get();
            borrarArchivo(e);
            e.setFotoNombreArchivo(null);
            e.setFotoNombreOriginal(null);
            e.setFotoContentType(null);
            e.setEstatus(0);
            e.setUserIdUpdate(currentUserService.getCurrentUserId());
            e.setDateUpdate(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
            lecturaRepository.save(e);
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Lectura eliminada");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al eliminar la lectura", e);
        }
    }

    // Consumo diario (m³/día) por encima del cual se avisa que conviene
    // revisar una posible fuga (una familia de 4 consume ~0.4-0.6 m³/día).
    private static final BigDecimal CONSUMO_DIARIO_ALTO_M3 = new BigDecimal("1.0");

    private record Punto(Integer id, LocalDate fecha, BigDecimal valor) {
    }

    // Convierte a DTO y calcula el consumo contra la lectura anterior POR
    // FECHA (si se captura una fecha anterior después, el cálculo sigue
    // siendo correcto). La base de comparación de la primera lectura es la
    // lectura inicial del Aviso de Instalación (con su fecha de instalación).
    private List<LecturaMedidorDto> enriquecer(List<LecturaMedidorEntity> lecturas) {
        Map<Integer, List<Punto>> puntosPorUsuario = new HashMap<>();
        for (LecturaMedidorEntity l : lecturas) {
            Integer uid = l.getWaterUser().getAguaUsuarioId();
            puntosPorUsuario.computeIfAbsent(uid, this::puntosDeUsuario);
        }
        List<LecturaMedidorDto> dtos = new ArrayList<>();
        for (LecturaMedidorEntity l : lecturas) {
            LecturaMedidorDto dto = toDto(l);
            List<Punto> puntos = puntosPorUsuario.get(l.getWaterUser().getAguaUsuarioId());
            int idx = -1;
            for (int i = 0; i < puntos.size(); i++) {
                if (l.getLecturaMedidorId() != null && l.getLecturaMedidorId().equals(puntos.get(i).id())) {
                    idx = i;
                    break;
                }
            }
            if (idx >= 0) {
                Punto actual = puntos.get(idx);
                dto.setLecturaM3(actual.valor());
                Punto inicial = puntos.stream().filter(pt -> pt.id() == null).findFirst().orElse(null);
                if (inicial != null && actual.valor() != null) {
                    dto.setLecturaInicialM3(inicial.valor());
                    dto.setConsumoDesdeInicialM3(actual.valor().subtract(inicial.valor()));
                }
                if (idx > 0 && actual.valor() != null) {
                    Punto ant = puntos.get(idx - 1);
                    dto.setFechaLecturaAnterior(ant.fecha());
                    dto.setLecturaAnteriorM3(ant.valor());
                    if (ant.valor() != null) {
                        BigDecimal consumo = actual.valor().subtract(ant.valor());
                        dto.setConsumoM3(consumo);
                        long dias = ant.fecha() != null && actual.fecha() != null
                                ? ChronoUnit.DAYS.between(ant.fecha(), actual.fecha()) : 0;
                        dto.setDiasDesdeAnterior(dias);
                        if (dias > 0) {
                            dto.setConsumoDiarioM3(consumo.divide(BigDecimal.valueOf(dias), 3, RoundingMode.HALF_UP));
                        }
                        if (consumo.signum() < 0) {
                            dto.setAlerta("Lectura menor a la anterior: revisa la captura");
                        } else if (dto.getConsumoDiarioM3() != null
                                && dto.getConsumoDiarioM3().compareTo(CONSUMO_DIARIO_ALTO_M3) > 0) {
                            dto.setAlerta("Consumo diario alto: revisar posible fuga");
                        }
                    }
                }
            }
            dtos.add(dto);
        }
        return dtos;
    }

    // Lecturas activas del usuario en orden cronológico (fecha, luego id),
    // precedidas por la lectura inicial del Aviso de Instalación si existe.
    private List<Punto> puntosDeUsuario(Integer aguaUsuarioId) {
        List<Punto> puntos = new ArrayList<>();
        avisoMedidorRepository
                .findByWaterUser_AguaUsuarioIdAndEstatusInOrderByFolioNotificacionDesc(aguaUsuarioId, List.of(1))
                .stream().findFirst().ifPresent(a -> {
                    BigDecimal inicial = parsear(a.getLecturaInicialMedidor());
                    if (inicial != null && a.getFechaInstalacion() != null) {
                        puntos.add(new Punto(null, a.getFechaInstalacion(), inicial));
                    }
                });
        List<LecturaMedidorEntity> todas = new ArrayList<>(lecturaRepository
                .findByWaterUser_AguaUsuarioIdAndEstatusOrderByFechaLecturaDescLecturaMedidorIdDesc(aguaUsuarioId, 1));
        todas.sort(Comparator.comparing(LecturaMedidorEntity::getFechaLectura, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(LecturaMedidorEntity::getLecturaMedidorId));
        for (LecturaMedidorEntity t : todas) {
            puntos.add(new Punto(t.getLecturaMedidorId(), t.getFechaLectura(), parsear(t.getLectura())));
        }
        // La lectura inicial va primero solo si no es posterior a la primera lectura capturada.
        puntos.sort(Comparator.comparing(Punto::fecha, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(p -> p.id() == null ? 0 : 1));
        return puntos;
    }

    // Lectura del medidor -> m³. Los dígitos del medidor vienen juntos
    // (negros = m³, 3 rojos = litros): "00010201" -> 10.201 m³. Por
    // compatibilidad, si trae punto decimal ("10.201") ya se toma como m³.
    private BigDecimal parsear(String texto) {
        if (texto == null) return null;
        String t = texto.trim().replace(" ", "").replace("|", "");
        if (t.matches("\\d+")) return new BigDecimal(t).movePointLeft(3);
        if (t.matches("\\d+\\.\\d+")) return new BigDecimal(t);
        return null;
    }

    // Medidores instalados: el Aviso de Instalación de Medidor activo más
    // reciente de cada usuario (serie, lectura inicial, fecha de instalación)
    // + su última lectura capturada.
    @Transactional(readOnly = true)
    public ResponseEntity<MedidorUsuarioRestResponse> listarMedidores() {
        MedidorUsuarioRestResponse response = new MedidorUsuarioRestResponse();
        try {
            List<AvisoMedidorEntity> avisos = avisoMedidorRepository.findByEstatusInOrderByFolioNotificacionDesc(List.of(1));
            Set<Integer> vistos = new HashSet<>();
            java.util.ArrayList<MedidorUsuarioDto> medidores = new java.util.ArrayList<>();
            for (AvisoMedidorEntity a : avisos) {
                WaterUserEntity u = a.getWaterUser();
                if (u == null || !vistos.add(u.getAguaUsuarioId())) {
                    continue; // solo el más reciente por usuario
                }
                var dto = new MedidorUsuarioDto();
                dto.setAguaUsuarioId(u.getAguaUsuarioId());
                dto.setNoUsuario(u.getNoUsuario());
                dto.setNombreUsuario(nombreCompleto(u.getPerson()));
                dto.setDomicilioToma(domicilio(u));
                dto.setFolioAvisoMedidor(a.getFolioNotificacion());
                dto.setFechaInstalacion(a.getFechaInstalacion());
                dto.setNoSerieMedidor(a.getNoSerieMedidor());
                dto.setLecturaInicial(a.getLecturaInicialMedidor());
                List<LecturaMedidorEntity> lecturas = lecturaRepository
                        .findByWaterUser_AguaUsuarioIdAndEstatusOrderByFechaLecturaDescLecturaMedidorIdDesc(u.getAguaUsuarioId(), 1);
                dto.setTotalLecturas(lecturas.size());
                if (!lecturas.isEmpty()) {
                    dto.setUltimaLectura(lecturas.get(0).getLectura());
                    dto.setFechaUltimaLectura(lecturas.get(0).getFechaLectura());
                }
                medidores.add(dto);
            }
            medidores.sort(java.util.Comparator.comparing(MedidorUsuarioDto::getNoUsuario, java.util.Comparator.nullsLast(Integer::compareTo)));
            response.setData(medidores);
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Medidores encontrados");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar los medidores", e);
        }
    }

    private String serieDelAviso(Integer aguaUsuarioId) {
        return avisoMedidorRepository
                .findByWaterUser_AguaUsuarioIdAndEstatusInOrderByFolioNotificacionDesc(aguaUsuarioId, List.of(1))
                .stream().findFirst().map(AvisoMedidorEntity::getNoSerieMedidor).orElse(null);
    }

    // Todas las lecturas activas; filtros opcionales por usuario y rango de fechas.
    @Transactional(readOnly = true)
    public ResponseEntity<LecturaMedidorRestResponse> listar(Integer aguaUsuarioId, LocalDate desde, LocalDate hasta) {
        LecturaMedidorRestResponse response = new LecturaMedidorRestResponse();
        try {
            List<LecturaMedidorEntity> lecturas;
            if (aguaUsuarioId != null) {
                lecturas = lecturaRepository
                        .findByWaterUser_AguaUsuarioIdAndEstatusOrderByFechaLecturaDescLecturaMedidorIdDesc(aguaUsuarioId, 1);
            } else if (desde != null && hasta != null) {
                lecturas = lecturaRepository
                        .findByEstatusAndFechaLecturaBetweenOrderByFechaLecturaDescLecturaMedidorIdDesc(1, desde, hasta);
            } else {
                lecturas = lecturaRepository.findByEstatusOrderByFechaLecturaDescLecturaMedidorIdDesc(1);
            }
            response.setData(enriquecer(lecturas));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Lecturas encontradas");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar las lecturas", e);
        }
    }

    @Transactional(readOnly = true)
    public ArchivoFoto obtenerFoto(Integer lecturaMedidorId) {
        Optional<LecturaMedidorEntity> opt = lecturaRepository.findById(lecturaMedidorId);
        if (opt.isEmpty() || opt.get().getFotoNombreArchivo() == null) {
            return null;
        }
        LecturaMedidorEntity e = opt.get();
        Path archivo = carpeta(e).resolve(e.getFotoNombreArchivo());
        if (!Files.exists(archivo)) {
            return null;
        }
        MediaType tipo;
        try {
            tipo = MediaType.parseMediaType(e.getFotoContentType() != null ? e.getFotoContentType() : "application/octet-stream");
        } catch (Exception ex) {
            tipo = MediaType.APPLICATION_OCTET_STREAM;
        }
        return new ArchivoFoto(new FileSystemResource(archivo), tipo);
    }

    private String validar(Integer aguaUsuarioId, LocalDate fechaLectura, String lectura, MultipartFile foto) {
        if (aguaUsuarioId == null) return "Selecciona el usuario";
        if (fechaLectura == null) return "Indica la fecha de la lectura";
        if (lectura == null || lectura.isBlank()) return "Indica la lectura del medidor";
        // Se captura TODO lo que marca el medidor (dígitos negros + rojos
        // juntos, ej. 00010201 = 10.201 m³); el sistema separa m³ y litros.
        if (!lectura.trim().matches("\\d{1,8}")) return "La lectura debe ser solo números, con todos los dígitos del medidor (hasta 8)";
        if (foto != null && !foto.isEmpty()) {
            String ct = foto.getContentType();
            if (ct == null || !ct.startsWith("image/")) return "Solo se aceptan imágenes";
        }
        return null;
    }

    private void guardarFoto(LecturaMedidorEntity e, MultipartFile foto) throws IOException {
        Path carpeta = carpeta(e);
        Files.createDirectories(carpeta);
        String original = foto.getOriginalFilename() != null ? foto.getOriginalFilename() : "foto";
        int punto = original.lastIndexOf('.');
        String extension = punto >= 0 ? original.substring(punto) : "";
        String nombre = UUID.randomUUID() + extension;
        foto.transferTo(carpeta.resolve(nombre));
        e.setFotoNombreArchivo(nombre);
        e.setFotoNombreOriginal(original);
        e.setFotoContentType(foto.getContentType());
    }

    private void borrarArchivo(LecturaMedidorEntity e) {
        if (e.getFotoNombreArchivo() == null) return;
        try {
            Files.deleteIfExists(carpeta(e).resolve(e.getFotoNombreArchivo()));
        } catch (IOException ex) {
            log.warn("No se pudo borrar la foto de la lectura {}: {}", e.getLecturaMedidorId(), ex.getMessage());
        }
    }

    private Path carpeta(LecturaMedidorEntity e) {
        return uploadsRoot.resolve(String.valueOf(e.getLecturaMedidorId()));
    }

    private LecturaMedidorDto toDto(LecturaMedidorEntity e) {
        var dto = new LecturaMedidorDto();
        dto.setLecturaMedidorId(e.getLecturaMedidorId());
        dto.setFechaLectura(e.getFechaLectura());
        dto.setLectura(e.getLectura());
        dto.setNoSerieMedidor(e.getNoSerieMedidor());
        dto.setObservaciones(e.getObservaciones());
        dto.setTieneFoto(e.getFotoNombreArchivo() != null);
        dto.setDateAdd(e.getDateAdd());
        WaterUserEntity u = e.getWaterUser();
        if (u != null) {
            dto.setAguaUsuarioId(u.getAguaUsuarioId());
            dto.setNoUsuario(u.getNoUsuario());
            dto.setNombreUsuario(nombreCompleto(u.getPerson()));
            dto.setDomicilioToma(domicilio(u));
        }
        return dto;
    }

    private String nombreCompleto(PersonEntity p) {
        if (p == null) return "";
        return String.join(" ", nn(p.getNombre()), nn(p.getNombre2()), nn(p.getApp()), nn(p.getApm()))
                .replaceAll("\\s+", " ").trim();
    }

    private String domicilio(WaterUserEntity user) {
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

    private String nn(String s) {
        return s != null ? s : "";
    }

    private String vacioANull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
