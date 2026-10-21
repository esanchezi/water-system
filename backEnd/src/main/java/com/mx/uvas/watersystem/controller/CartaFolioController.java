package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.response.CartaFolioRestResponse;
import com.mx.uvas.watersystem.services.impl.CartaFolioService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Buscar un folio de carta en todos los tipos -- ver CartaFolioService.
@RestController
@RequestMapping(path = "/api/v1/cartaFolio")
@AllArgsConstructor
public class CartaFolioController {

    private final CartaFolioService cartaFolioService;

    @GetMapping("/{folio}")
    public ResponseEntity<CartaFolioRestResponse> buscar(@PathVariable Integer folio) {
        return cartaFolioService.buscar(folio);
    }
}
