package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.response.AvisoComiteFotoRestResponse;
import com.mx.uvas.watersystem.services.IAvisoComiteFotoService;
import lombok.AllArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

// Fotos de respaldo de la entrega de un aviso del Comité (ver
// AvisoComiteFotoService) -- mismo patrón que AvisoBombaFotoController.
@RestController
@RequestMapping(path = "/api/v1/avisoComite")
@AllArgsConstructor
public class AvisoComiteFotoController {

    private final IAvisoComiteFotoService avisoComiteFotoService;

    @PostMapping("/{avisoComiteId}/fotos")
    public ResponseEntity<AvisoComiteFotoRestResponse> subir(
            @PathVariable Integer avisoComiteId,
            @RequestParam("archivo") MultipartFile archivo) {
        return avisoComiteFotoService.subir(avisoComiteId, archivo);
    }

    @GetMapping("/{avisoComiteId}/fotos")
    public ResponseEntity<AvisoComiteFotoRestResponse> listar(@PathVariable Integer avisoComiteId) {
        return avisoComiteFotoService.listarPorAviso(avisoComiteId);
    }

    @DeleteMapping("/fotos/{fotoId}")
    public ResponseEntity<AvisoComiteFotoRestResponse> eliminar(@PathVariable Integer fotoId) {
        return avisoComiteFotoService.eliminar(fotoId);
    }

    // Sirve el archivo real -- sigue protegido por el mismo filtro JWT que
    // el resto de /api/v1/**, así que hay que mandar el Authorization al
    // pedir la imagen (el <img> del front la trae como blob, no con src
    // directo, precisamente por esto).
    @GetMapping("/fotos/{fotoId}/archivo")
    public ResponseEntity<Resource> archivo(@PathVariable Integer fotoId) {
        IAvisoComiteFotoService.ArchivoFoto archivoFoto = avisoComiteFotoService.obtenerArchivo(fotoId);
        if (archivoFoto == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(archivoFoto.contentType())
                .body(archivoFoto.resource());
    }
}
