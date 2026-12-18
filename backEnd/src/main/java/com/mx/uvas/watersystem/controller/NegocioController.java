package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.NegocioCuotaDto;
import com.mx.uvas.watersystem.dto.NegocioDto;
import com.mx.uvas.watersystem.model.NivelCuotaMontoEntity;
import com.mx.uvas.watersystem.model.ReglaNivelNegocioEntity;
import com.mx.uvas.watersystem.response.RestResponse;
import com.mx.uvas.watersystem.services.impl.NegocioService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

// Negocios (usuarios con es_negocio = 1) y su cuota por nivel.
@RestController
@RequestMapping(path = "/api/v1/negocio")
@AllArgsConstructor
public class NegocioController {

    private final NegocioService service;

    @GetMapping("/usuario/{aguaUsuarioId}/base")
    public ResponseEntity<RestResponse<com.mx.uvas.watersystem.dto.NegocioBaseUsuarioDto>> baseDeUsuario(@PathVariable Integer aguaUsuarioId) {
        return service.baseDeUsuario(aguaUsuarioId);
    }

    @PostMapping("/sugerir")
    public ResponseEntity<RestResponse<NegocioCuotaDto>> sugerir(@RequestBody NegocioDto dto) {
        return service.sugerir(dto);
    }

    @GetMapping
    public ResponseEntity<RestResponse<NegocioDto>> listar() {
        return service.listar();
    }

    @GetMapping("/{negocioId}")
    public ResponseEntity<RestResponse<NegocioDto>> porId(@PathVariable Integer negocioId) {
        return service.porId(negocioId);
    }

    @PostMapping
    public ResponseEntity<RestResponse<NegocioDto>> crear(@RequestBody NegocioDto dto) {
        return service.guardar(null, dto);
    }

    @PutMapping("/{negocioId}")
    public ResponseEntity<RestResponse<NegocioDto>> actualizar(@PathVariable Integer negocioId, @RequestBody NegocioDto dto) {
        return service.guardar(negocioId, dto);
    }

    @PutMapping("/{negocioId}/deactivate")
    public ResponseEntity<RestResponse<NegocioDto>> desactivar(@PathVariable Integer negocioId) {
        return service.desactivar(negocioId);
    }

    @GetMapping("/casa/{casaId}")
    public ResponseEntity<RestResponse<NegocioDto>> porCasa(@PathVariable Integer casaId) {
        return service.porCasa(casaId);
    }

    @GetMapping("/mapa")
    public ResponseEntity<RestResponse<com.mx.uvas.watersystem.dto.NegocioMapaDto>> mapa() {
        return service.mapa();
    }

    @GetMapping("/niveles")
    public ResponseEntity<RestResponse<NivelCuotaMontoEntity>> niveles() {
        return service.niveles();
    }

    @PutMapping("/niveles/{id}")
    public ResponseEntity<RestResponse<NivelCuotaMontoEntity>> actualizarNivel(@PathVariable Integer id, @RequestBody Map<String, Object> body) {
        return service.actualizarNivel(id, body);
    }

    @GetMapping("/reglas")
    public ResponseEntity<RestResponse<ReglaNivelNegocioEntity>> reglas() {
        return service.reglas();
    }

    @PutMapping("/reglas/{id}")
    public ResponseEntity<RestResponse<ReglaNivelNegocioEntity>> actualizarRegla(@PathVariable Integer id, @RequestBody Map<String, Object> body) {
        return service.actualizarRegla(id, body);
    }
}
