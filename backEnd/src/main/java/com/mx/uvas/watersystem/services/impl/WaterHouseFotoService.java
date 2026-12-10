package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.WaterHouseFotoDto;
import com.mx.uvas.watersystem.model.WaterHouseEntity;
import com.mx.uvas.watersystem.model.WaterHouseFotoEntity;
import com.mx.uvas.watersystem.repositories.IWaterHouseFotoRepository;
import com.mx.uvas.watersystem.repositories.IWaterHouseRepository;
import com.mx.uvas.watersystem.response.WaterHouseFotoRestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.CurrentUserService;
import com.mx.uvas.watersystem.utils.ResponseHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// Fotos físicas de las casas, con historial (ver WaterHouseFotoEntity).
@Transactional
@Service
@Slf4j
public class WaterHouseFotoService {

    public record ArchivoFoto(FileSystemResource resource, MediaType contentType) { }

    private final IWaterHouseFotoRepository fotoRepository;
    private final IWaterHouseRepository houseRepository;
    private final CurrentUserService currentUserService;
    private final Path uploadsRoot;

    public WaterHouseFotoService(IWaterHouseFotoRepository fotoRepository,
                                 IWaterHouseRepository houseRepository,
                                 CurrentUserService currentUserService,
                                 @Value("${app.uploads.dir}") String uploadsDir) {
        this.fotoRepository = fotoRepository;
        this.houseRepository = houseRepository;
        this.currentUserService = currentUserService;
        this.uploadsRoot = Path.of(uploadsDir, "casas");
    }

    public ResponseEntity<WaterHouseFotoRestResponse> subir(Integer casaId, MultipartFile archivo, LocalDate fechaFoto, String nota) {
        WaterHouseFotoRestResponse response = new WaterHouseFotoRestResponse();
        try {
            if (archivo == null || archivo.isEmpty()) {
                return ResponseHandler.handleBadRequest(response, "No se recibió ningún archivo");
            }
            String contentType = archivo.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) {
                return ResponseHandler.handleBadRequest(response, "Solo se aceptan imágenes");
            }
            Optional<WaterHouseEntity> casaOpt = houseRepository.findById(casaId);
            if (casaOpt.isEmpty()) {
                return ResponseHandler.handleNotFoundException(response, "Casa no encontrada con id: " + casaId);
            }
            Path carpeta = uploadsRoot.resolve(String.valueOf(casaId));
            Files.createDirectories(carpeta);

            String nombreOriginal = archivo.getOriginalFilename() != null ? archivo.getOriginalFilename() : "foto";
            String extension = "";
            int punto = nombreOriginal.lastIndexOf('.');
            if (punto >= 0) extension = nombreOriginal.substring(punto);
            String nombreArchivo = UUID.randomUUID() + extension;
            archivo.transferTo(carpeta.resolve(nombreArchivo));

            WaterHouseFotoEntity foto = WaterHouseFotoEntity.builder()
                    .nombreArchivo(nombreArchivo)
                    .nombreOriginal(nombreOriginal)
                    .contentType(contentType)
                    .fechaFoto(fechaFoto != null ? fechaFoto : LocalDate.now())
                    .nota(nota != null && !nota.isBlank() ? nota.trim() : null)
                    .estatus(1)
                    .userIdAdd(currentUserService.getCurrentUserId())
                    .dateAdd(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                    .waterHouse(casaOpt.get())
                    .build();
            response.setData(List.of(aDto(fotoRepository.save(foto))));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Foto guardada");
            return ResponseEntity.ok(response);
        } catch (IOException e) {
            return ResponseHandler.handleInternalServerError(response, "No se pudo guardar el archivo en el servidor", e);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al subir la foto", e);
        }
    }

    @Transactional(readOnly = true)
    public ResponseEntity<WaterHouseFotoRestResponse> listar(Integer casaId) {
        WaterHouseFotoRestResponse response = new WaterHouseFotoRestResponse();
        try {
            response.setData(fotoRepository
                    .findByWaterHouse_CasaIdAndEstatusOrderByFechaFotoDescFotoIdDesc(casaId, 1)
                    .stream().map(this::aDto).toList());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Fotos encontradas");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar las fotos", e);
        }
    }

    // No se borra: se cancela (el archivo se conserva en disco).
    public ResponseEntity<WaterHouseFotoRestResponse> cancelar(Integer fotoId) {
        WaterHouseFotoRestResponse response = new WaterHouseFotoRestResponse();
        try {
            Optional<WaterHouseFotoEntity> opt = fotoRepository.findById(fotoId);
            if (opt.isEmpty()) {
                return ResponseHandler.handleNotFoundException(response, "Foto no encontrada con id: " + fotoId);
            }
            opt.get().setEstatus(0);
            fotoRepository.save(opt.get());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Foto cancelada");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al cancelar la foto", e);
        }
    }

    @Transactional(readOnly = true)
    public ArchivoFoto obtenerArchivo(Integer fotoId) {
        Optional<WaterHouseFotoEntity> opt = fotoRepository.findById(fotoId);
        if (opt.isEmpty()) return null;
        WaterHouseFotoEntity foto = opt.get();
        Path archivo = uploadsRoot.resolve(String.valueOf(foto.getWaterHouse().getCasaId())).resolve(foto.getNombreArchivo());
        if (!Files.exists(archivo)) return null;
        MediaType tipo;
        try {
            tipo = MediaType.parseMediaType(foto.getContentType() != null ? foto.getContentType() : "application/octet-stream");
        } catch (Exception e) {
            tipo = MediaType.APPLICATION_OCTET_STREAM;
        }
        return new ArchivoFoto(new FileSystemResource(archivo), tipo);
    }

    private WaterHouseFotoDto aDto(WaterHouseFotoEntity f) {
        WaterHouseFotoDto d = new WaterHouseFotoDto();
        d.setFotoId(f.getFotoId());
        d.setCasaId(f.getWaterHouse().getCasaId());
        d.setNombreOriginal(f.getNombreOriginal());
        d.setFechaFoto(f.getFechaFoto());
        d.setNota(f.getNota());
        d.setDateAdd(f.getDateAdd());
        return d;
    }
}
