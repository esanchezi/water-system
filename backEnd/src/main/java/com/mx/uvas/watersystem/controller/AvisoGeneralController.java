package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.*;
import com.mx.uvas.watersystem.services.impl.AvisoGeneralService;
import com.mx.uvas.watersystem.utils.RestResponse;
import lombok.AllArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

// Avisos generales con soporte de firmas de enterado -- ver AvisoGeneralService.
@RestController
@RequestMapping(path = "/api/v1/avisoGeneral")
@AllArgsConstructor
public class AvisoGeneralController {

    private final AvisoGeneralService service;

    @GetMapping
    public ResponseEntity<RestResponse<AvisoGeneralDto>> listar() {
        return service.listar();
    }

    @PostMapping
    public ResponseEntity<RestResponse<AvisoGeneralDto>> crear(@RequestBody AvisoGeneralRequestDto req) {
        return service.crear(req);
    }

    @PutMapping("/{id}")
    public ResponseEntity<RestResponse<AvisoGeneralDto>> actualizar(@PathVariable Integer id, @RequestBody AvisoGeneralRequestDto req) {
        return service.actualizar(id, req);
    }

    // Hojas de firma (fotos)
    @PostMapping("/{id}/fotos")
    public ResponseEntity<RestResponse<AvisoGeneralFotoDto>> subirFoto(@PathVariable Integer id,
                                                                       @RequestParam("archivo") MultipartFile archivo,
                                                                       @RequestParam(value = "hojaNo", required = false) Integer hojaNo) {
        return service.subirFoto(id, archivo, hojaNo);
    }

    @GetMapping("/{id}/fotos")
    public ResponseEntity<RestResponse<AvisoGeneralFotoDto>> listarFotos(@PathVariable Integer id) {
        return service.listarFotos(id);
    }

    @PutMapping("/fotos/{fotoId}/hoja")
    public ResponseEntity<RestResponse<AvisoGeneralFotoDto>> cambiarHoja(@PathVariable Integer fotoId,
                                                                         @RequestParam("hojaNo") Integer hojaNo) {
        return service.cambiarHoja(fotoId, hojaNo);
    }

    @DeleteMapping("/fotos/{fotoId}")
    public ResponseEntity<RestResponse<AvisoGeneralFotoDto>> eliminarFoto(@PathVariable Integer fotoId) {
        return service.eliminarFoto(fotoId);
    }

    // Protegido por JWT: el front lo pide como blob.
    @GetMapping("/fotos/{fotoId}/archivo")
    public ResponseEntity<Resource> archivo(@PathVariable Integer fotoId) {
        AvisoGeneralService.ArchivoFoto a = service.obtenerArchivo(fotoId);
        if (a == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().contentType(a.contentType()).body(a.resource());
    }

    // Enterados
    @GetMapping("/{id}/usuarios")
    public ResponseEntity<RestResponse<AvisoGeneralEnteradoDto>> estadoUsuarios(@PathVariable Integer id) {
        return service.estadoUsuarios(id);
    }

    @PostMapping("/{id}/enterados")
    public ResponseEntity<RestResponse<AvisoGeneralEnteradoDto>> registrarEnterado(@PathVariable Integer id,
                                                                                   @RequestBody AvisoGeneralEnteradoRequestDto req) {
        return service.registrarEnterado(id, req);
    }

    @PutMapping("/enterados/{enteradoId}/anular")
    public ResponseEntity<RestResponse<AvisoGeneralEnteradoDto>> anular(@PathVariable Integer enteradoId,
                                                                        @RequestBody AvisoGeneralEnteradoRequestDto req) {
        return service.anularEnterado(enteradoId, req != null ? req.getMotivoAnulacion() : null);
    }

    @GetMapping("/usuario/{aguaUsuarioId}")
    public ResponseEntity<RestResponse<AvisoGeneralEnteradoDto>> porUsuario(@PathVariable Integer aguaUsuarioId) {
        return service.porUsuario(aguaUsuarioId);
    }
}
