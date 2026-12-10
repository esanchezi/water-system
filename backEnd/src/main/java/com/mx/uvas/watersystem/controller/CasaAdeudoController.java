package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.CasaAdeudoDto;
import com.mx.uvas.watersystem.response.RestResponse;
import com.mx.uvas.watersystem.services.impl.CasaAdeudoService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/v1/casaAdeudo")
@AllArgsConstructor
public class CasaAdeudoController {

    private final CasaAdeudoService service;

    @GetMapping("/{casaId}")
    public ResponseEntity<RestResponse<CasaAdeudoDto>> porCasa(@PathVariable Integer casaId) {
        return service.porCasa(casaId);
    }
}
