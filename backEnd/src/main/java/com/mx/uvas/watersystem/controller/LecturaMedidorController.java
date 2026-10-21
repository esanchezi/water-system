package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.response.LecturaMedidorRestResponse;
import com.mx.uvas.watersystem.response.MedidorUsuarioRestResponse;
import com.mx.uvas.watersystem.services.impl.LecturaMedidorService;
import lombok.AllArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

// Captura de lecturas de medidor (fecha + lectura + foto). Alta y edición
// van como multipart para mandar los datos y la foto en una sola llamada.
@RestController
@RequestMapping(path = "/api/v1/lecturaMedidor")
@AllArgsConstructor
public class LecturaMedidorController {

    private final LecturaMedidorService lecturaMedidorService;

    // Usuarios con medidor instalado (según su Aviso de Instalación) y su
    // última lectura -- base para capturar lecturas.
    @GetMapping("/medidores")
    public ResponseEntity<MedidorUsuarioRestResponse> medidores() {
        return lecturaMedidorService.listarMedidores();
    }

    @GetMapping
    public ResponseEntity<LecturaMedidorRestResponse> listar(
            @RequestParam(required = false) Integer aguaUsuarioId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return lecturaMedidorService.listar(aguaUsuarioId, desde, hasta);
    }

    @PostMapping(consumes = "multipart/form-data")
    public ResponseEntity<LecturaMedidorRestResponse> crear(
            @RequestParam Integer aguaUsuarioId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaLectura,
            @RequestParam String lectura,
            @RequestParam(required = false) String noSerieMedidor,
            @RequestParam(required = false) String observaciones,
            @RequestParam(value = "foto", required = false) MultipartFile foto) {
        return lecturaMedidorService.crear(aguaUsuarioId, fechaLectura, lectura, noSerieMedidor, observaciones, foto);
    }

    @PutMapping(path = "/{lecturaMedidorId}", consumes = "multipart/form-data")
    public ResponseEntity<LecturaMedidorRestResponse> actualizar(
            @PathVariable Integer lecturaMedidorId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaLectura,
            @RequestParam String lectura,
            @RequestParam(required = false) String noSerieMedidor,
            @RequestParam(required = false) String observaciones,
            @RequestParam(value = "foto", required = false) MultipartFile foto) {
        return lecturaMedidorService.actualizar(lecturaMedidorId, fechaLectura, lectura, noSerieMedidor, observaciones, foto);
    }

    // Agrega o reemplaza solo la foto de una lectura ya registrada.
    @PutMapping(path = "/{lecturaMedidorId}/foto", consumes = "multipart/form-data")
    public ResponseEntity<LecturaMedidorRestResponse> guardarFoto(
            @PathVariable Integer lecturaMedidorId,
            @RequestParam("foto") MultipartFile foto) {
        return lecturaMedidorService.guardarFoto(lecturaMedidorId, foto);
    }

    @DeleteMapping("/{lecturaMedidorId}")
    public ResponseEntity<LecturaMedidorRestResponse> eliminar(@PathVariable Integer lecturaMedidorId) {
        return lecturaMedidorService.eliminar(lecturaMedidorId);
    }

    // Sirve la foto -- protegido por JWT como el resto de /api/v1/**, por
    // eso el frontend la pide como blob.
    @GetMapping("/{lecturaMedidorId}/foto")
    public ResponseEntity<Resource> foto(@PathVariable Integer lecturaMedidorId) {
        LecturaMedidorService.ArchivoFoto archivo = lecturaMedidorService.obtenerFoto(lecturaMedidorId);
        if (archivo == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().contentType(archivo.contentType()).body(archivo.resource());
    }
}
