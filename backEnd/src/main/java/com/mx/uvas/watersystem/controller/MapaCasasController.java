package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.MapaCasaDto;
import com.mx.uvas.watersystem.response.RestResponse;
import com.mx.uvas.watersystem.services.impl.MapaCasasService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/v1/mapaCasas")
@AllArgsConstructor
public class MapaCasasController {

    private final MapaCasasService service;

    @GetMapping
    public ResponseEntity<RestResponse<MapaCasaDto>> listar() {
        return service.listar();
    }
}
