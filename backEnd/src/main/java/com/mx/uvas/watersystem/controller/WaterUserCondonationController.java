package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.WaterUserCondonationDto;
import com.mx.uvas.watersystem.response.WaterUserCondonationRestResponse;
import com.mx.uvas.watersystem.services.IWaterUserCondonationService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/v1/condonacionLuz")
@AllArgsConstructor
public class WaterUserCondonationController {

    private final IWaterUserCondonationService condonationService;

    @Operation(summary = "Lista las condonaciones de luz de un usuario (activas y dadas de baja)")
    @GetMapping("/{noUser}")
    public ResponseEntity<WaterUserCondonationRestResponse> findByNoUser(@PathVariable Integer noUser) {
        return condonationService.findByNoUser(noUser);
    }

    @Operation(summary = "Registra una condonación de luz: año completo, meses o monto")
    @PostMapping("/{aguaUsuarioId}")
    public ResponseEntity<WaterUserCondonationRestResponse> create(@PathVariable Integer aguaUsuarioId,
                                                                    @RequestBody WaterUserCondonationDto request) {
        return condonationService.create(aguaUsuarioId, request);
    }

    @Operation(summary = "Baja lógica de una condonación")
    @PutMapping("/{condonacionId}/deactivate")
    public ResponseEntity<WaterUserCondonationRestResponse> deactivate(@PathVariable Integer condonacionId) {
        return condonationService.deactivate(condonacionId);
    }
}
