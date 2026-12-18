package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.CuotaAnioPendienteDto;
import com.mx.uvas.watersystem.response.RestResponse;
import com.mx.uvas.watersystem.services.impl.CuotaAnioService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

// Apertura de ano: cuotas que se ocupan y todavia no tienen monto del ano.
@RestController
@RequestMapping(path = "/api/v1/fee/anio")
@AllArgsConstructor
public class CuotaAnioController {

    private final CuotaAnioService service;

    @GetMapping("/{anio}/pendientes")
    public ResponseEntity<RestResponse<CuotaAnioPendienteDto>> pendientes(@PathVariable Integer anio) {
        return service.pendientes(anio);
    }

    @PostMapping("/{anio}/aplicar")
    public ResponseEntity<RestResponse<Integer>> aplicar(@PathVariable Integer anio,
                                                         @RequestBody List<Map<String, Object>> items) {
        return service.aplicar(anio, items);
    }
}
