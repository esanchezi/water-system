package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.response.WaterHouseFotoRestResponse;
import com.mx.uvas.watersystem.services.impl.WaterHouseFotoService;
import lombok.AllArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

// Fotos físicas de la casa con historial (ver WaterHouseFotoService).
@RestController
@RequestMapping(path = "/api/v1/casaFoto")
@AllArgsConstructor
public class WaterHouseFotoController {

    private final WaterHouseFotoService service;

    @PostMapping("/{casaId}")
    public ResponseEntity<WaterHouseFotoRestResponse> subir(
            @PathVariable Integer casaId,
            @RequestParam("archivo") MultipartFile archivo,
            @RequestParam(value = "fechaFoto", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFoto,
            @RequestParam(value = "nota", required = false) String nota) {
        return service.subir(casaId, archivo, fechaFoto, nota);
    }

    @GetMapping("/{casaId}")
    public ResponseEntity<WaterHouseFotoRestResponse> listar(@PathVariable Integer casaId) {
        return service.listar(casaId);
    }

    @DeleteMapping("/foto/{fotoId}")
    public ResponseEntity<WaterHouseFotoRestResponse> cancelar(@PathVariable Integer fotoId) {
        return service.cancelar(fotoId);
    }

    @GetMapping("/foto/{fotoId}/archivo")
    public ResponseEntity<Resource> archivo(@PathVariable Integer fotoId) {
        WaterHouseFotoService.ArchivoFoto a = service.obtenerArchivo(fotoId);
        if (a == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().contentType(a.contentType()).body(a.resource());
    }
}
