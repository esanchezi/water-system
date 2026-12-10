package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.WaterProyectoAsignarDto;
import com.mx.uvas.watersystem.dto.WaterProyectoDto;
import com.mx.uvas.watersystem.response.WaterProyectoRestResponse;
import com.mx.uvas.watersystem.services.impl.WaterProyectoService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// Proyectos / obras a los que se asignan gastos (ver WaterProyectoService).
@RestController
@RequestMapping(path = "/api/v1/proyecto")
@AllArgsConstructor
public class WaterProyectoController {

    private final WaterProyectoService service;

    @GetMapping
    public ResponseEntity<WaterProyectoRestResponse> listar() {
        return service.listar();
    }

    @PostMapping
    public ResponseEntity<WaterProyectoRestResponse> crear(@RequestBody WaterProyectoDto dto) {
        return service.guardar(null, dto);
    }

    @PutMapping("/{id}")
    public ResponseEntity<WaterProyectoRestResponse> actualizar(@PathVariable Integer id, @RequestBody WaterProyectoDto dto) {
        return service.guardar(id, dto);
    }

    @PutMapping("/{id}/deactivate")
    public ResponseEntity<WaterProyectoRestResponse> desactivar(@PathVariable Integer id) {
        return service.desactivar(id);
    }

    @PutMapping("/asignar")
    public ResponseEntity<WaterProyectoRestResponse> asignar(@RequestBody WaterProyectoAsignarDto req) {
        return service.asignar(req);
    }
}
