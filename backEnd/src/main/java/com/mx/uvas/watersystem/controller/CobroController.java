package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.CobroSugeridoDto;
import com.mx.uvas.watersystem.services.impl.CobroSugeridoService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.NoSuchElementException;

@RestController
@RequestMapping(path = "/api/v1/cobro")
@AllArgsConstructor
public class CobroController {

    private final CobroSugeridoService cobroSugeridoService;

    // Reparto sugerido por prelación. Sin "monto" solo regresa lo adeudado.
    @GetMapping("/{noUsuario}")
    public ResponseEntity<CobroSugeridoDto> sugerir(@PathVariable Integer noUsuario,
                                                    @RequestParam(required = false) Double monto) {
        try {
            return ResponseEntity.ok(cobroSugeridoService.calcular(noUsuario, monto));
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
