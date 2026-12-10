package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.UsuarioAlertasCasaDto;
import com.mx.uvas.watersystem.response.RestResponse;
import com.mx.uvas.watersystem.services.impl.UsuarioAlertasService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/v1/usuarioAlertas")
@AllArgsConstructor
public class UsuarioAlertasController {

    private final UsuarioAlertasService service;

    @GetMapping("/{aguaUsuarioId}")
    public ResponseEntity<RestResponse<UsuarioAlertasCasaDto>> porUsuario(@PathVariable Integer aguaUsuarioId) {
        return service.porUsuario(aguaUsuarioId);
    }
}
