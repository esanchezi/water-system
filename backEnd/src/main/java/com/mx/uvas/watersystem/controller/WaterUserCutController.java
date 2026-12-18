package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.WaterUserCutDto;
import com.mx.uvas.watersystem.response.WaterUserCutRestResponse;
import com.mx.uvas.watersystem.services.IWaterUserCutService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/v1/corteUsuario")
@AllArgsConstructor
public class WaterUserCutController {

    private final IWaterUserCutService cutService;

    @Operation(summary = "Lista los cortes de un usuario")
    @GetMapping("/{noUser}")
    public ResponseEntity<WaterUserCutRestResponse> findByNoUser(@PathVariable Integer noUser) {
        return cutService.findByNoUser(noUser);
    }

    @Operation(summary = "Registra el corte del servicio a un usuario")
    @PostMapping("/{aguaUsuarioId}")
    public ResponseEntity<WaterUserCutRestResponse> create(@PathVariable Integer aguaUsuarioId,
                                                            @RequestBody WaterUserCutDto request) {
        return cutService.create(aguaUsuarioId, request);
    }

    @Operation(summary = "Registra la reconexión de un corte")
    @PutMapping("/{corteId}/reconectar")
    public ResponseEntity<WaterUserCutRestResponse> reconnect(@PathVariable Integer corteId,
                                                               @RequestBody WaterUserCutDto request) {
        return cutService.reconnect(corteId, request);
    }

    @Operation(summary = "Baja lógica de un corte")
    @PutMapping("/{corteId}/deactivate")
    public ResponseEntity<WaterUserCutRestResponse> deactivate(@PathVariable Integer corteId) {
        return cutService.deactivate(corteId);
    }
}
