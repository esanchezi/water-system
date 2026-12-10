package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.AvisoComiteEntregaRequestDto;
import com.mx.uvas.watersystem.dto.AvisoComiteGenerarRequestDto;
import com.mx.uvas.watersystem.dto.AvisoComiteResultadoRequestDto;
import com.mx.uvas.watersystem.response.AvisoComiteRestResponse;
import com.mx.uvas.watersystem.services.impl.AvisoComiteService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/v1/avisoComite")
@AllArgsConstructor
@Slf4j
public class AvisoComiteController {

    private final AvisoComiteService avisoComiteService;

    @GetMapping("/historial")
    public ResponseEntity<AvisoComiteRestResponse> historial() {
        return avisoComiteService.historial();
    }

    // Historial completo de un usuario específico -- para el acordeón
    // "Cartas generadas" en su ficha.
    @GetMapping("/porUsuario/{aguaUsuarioId}")
    public ResponseEntity<AvisoComiteRestResponse> porUsuario(@PathVariable Integer aguaUsuarioId) {
        return avisoComiteService.porUsuario(aguaUsuarioId);
    }

    @PutMapping("/{avisoComiteId}/entregar")
    public ResponseEntity<AvisoComiteRestResponse> marcarEntregada(
            @PathVariable Integer avisoComiteId,
            @RequestBody AvisoComiteEntregaRequestDto request) {
        return avisoComiteService.marcarEntregada(avisoComiteId, request);
    }

    // Reimprime el PDF de un aviso ya generado (mismo folio).
    @GetMapping("/{avisoComiteId}/reimprimir")
    public ResponseEntity<byte[]> reimprimir(@PathVariable Integer avisoComiteId) {
        try {
            byte[] pdf = avisoComiteService.reimprimir(avisoComiteId);
            if (pdf == null) {
                return errorResponse("Aviso no encontrado");
            }
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDisposition(ContentDisposition.attachment().filename("aviso_comite_reimpresion.pdf").build());
            return new ResponseEntity<>(pdf, headers, HttpStatus.OK);
        } catch (Exception e) {
            log.error("Error al reimprimir el aviso del Comité", e);
            return errorResponse("Error al reimprimir el aviso");
        }
    }

    @PutMapping("/{avisoComiteId}/resultado")
    public ResponseEntity<AvisoComiteRestResponse> resultado(
            @PathVariable Integer avisoComiteId,
            @RequestBody AvisoComiteResultadoRequestDto request) {
        return avisoComiteService.registrarResultado(avisoComiteId, request);
    }

    @PutMapping("/{avisoComiteId}/cancelar")
    public ResponseEntity<AvisoComiteRestResponse> cancelar(@PathVariable Integer avisoComiteId) {
        return avisoComiteService.cancelar(avisoComiteId);
    }

    @PutMapping("/{avisoComiteId}/reactivar")
    public ResponseEntity<AvisoComiteRestResponse> reactivar(@PathVariable Integer avisoComiteId) {
        return avisoComiteService.reactivar(avisoComiteId);
    }

    // Regresa el PDF directo (no un BaseRestResponse en JSON) -- mismo
    // patrón que el resto de los controladores de avisos.
    @PostMapping("/generar")
    public ResponseEntity<byte[]> generar(@RequestBody AvisoComiteGenerarRequestDto request) {
        try {
            if (request.getAguaUsuarioId() == null) {
                return errorResponse("Selecciona el usuario");
            }
            if (request.getResolucion() == null || request.getResolucion().isBlank()) {
                return errorResponse("Indica la resolución del Comité");
            }

            AvisoComiteService.GenerarAvisoComiteResultado resultado = avisoComiteService.generar(request);

            if (!resultado.generado()) {
                return errorResponse("No se pudo generar el aviso para el usuario seleccionado");
            }

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDisposition(ContentDisposition.attachment().filename("aviso_comite.pdf").build());
            return new ResponseEntity<>(resultado.pdfBytes(), headers, HttpStatus.OK);
        } catch (Exception e) {
            log.error("Error al generar el aviso del Comité", e);
            return errorResponse("Error al generar el aviso");
        }
    }

    private ResponseEntity<byte[]> errorResponse(String mensaje) {
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-Error-Message", mensaje);
        return new ResponseEntity<>(new byte[0], headers, HttpStatus.BAD_REQUEST);
    }
}
