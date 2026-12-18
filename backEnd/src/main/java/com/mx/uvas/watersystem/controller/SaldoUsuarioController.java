package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.SaldoPendienteDto;
import com.mx.uvas.watersystem.services.impl.SaldoPendienteService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.NoSuchElementException;

@RestController
@RequestMapping(path = "/api/v1/saldoUsuario")
@AllArgsConstructor
public class SaldoUsuarioController {

    private final SaldoPendienteService saldoPendienteService;

    // Lo que el usuario (por su N° de usuario) todavía debe hoy.
    @GetMapping("/{noUsuario}")
    public ResponseEntity<SaldoPendienteDto> porNoUsuario(@PathVariable Integer noUsuario) {
        try {
            return ResponseEntity.ok(saldoPendienteService.porNoUsuario(noUsuario));
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
