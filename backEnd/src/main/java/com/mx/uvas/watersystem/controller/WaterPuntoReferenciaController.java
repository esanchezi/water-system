package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.WaterPuntoReferenciaDto;
import com.mx.uvas.watersystem.response.WaterPuntoReferenciaRestResponse;
import com.mx.uvas.watersystem.services.impl.WaterPuntoReferenciaService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// Puntos de referencia del mapa (escuela, pozo, templo, jardin).
@RestController
@RequestMapping(path = "/api/v1/puntoReferencia")
@AllArgsConstructor
public class WaterPuntoReferenciaController {

    private final WaterPuntoReferenciaService service;

    @GetMapping
    public ResponseEntity<WaterPuntoReferenciaRestResponse> listar() {
        return service.listar();
    }

    @PostMapping
    public ResponseEntity<WaterPuntoReferenciaRestResponse> crear(@RequestBody WaterPuntoReferenciaDto dto) {
        return service.guardar(null, dto);
    }

    @PutMapping("/{id}")
    public ResponseEntity<WaterPuntoReferenciaRestResponse> actualizar(@PathVariable Integer id, @RequestBody WaterPuntoReferenciaDto dto) {
        return service.guardar(id, dto);
    }

    @PutMapping("/{id}/deactivate")
    public ResponseEntity<WaterPuntoReferenciaRestResponse> eliminar(@PathVariable Integer id) {
        return service.eliminar(id);
    }
}
