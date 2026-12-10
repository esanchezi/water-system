package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.WaterAgreementDto;
import com.mx.uvas.watersystem.response.WaterAgreementRestResponse;
import com.mx.uvas.watersystem.services.IWaterAgreementService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/v1/waterAgreement")
@AllArgsConstructor
public class WaterAgreementController {

    private final IWaterAgreementService waterAgreementService;

    @GetMapping("/")
    public ResponseEntity<WaterAgreementRestResponse> getAll() {
        return waterAgreementService.findAll();
    }

    @GetMapping("/{noUser}")
    public ResponseEntity<WaterAgreementRestResponse> searchByUser(@PathVariable Integer noUser) {
        return waterAgreementService.findByNoUser(noUser);
    }

    @PutMapping("/{aguaConvenioId}")
    public ResponseEntity<WaterAgreementRestResponse> actualizar(@PathVariable Integer aguaConvenioId,
                                                                 @RequestBody WaterAgreementDto request) {
        return waterAgreementService.actualizar(aguaConvenioId, request);
    }

    @PutMapping("/{aguaConvenioId}/estatus")
    public ResponseEntity<WaterAgreementRestResponse> cambiarEstatus(@PathVariable Integer aguaConvenioId,
                                                                     @RequestBody WaterAgreementDto request) {
        return waterAgreementService.cambiarEstatus(aguaConvenioId, request.getEstatusConvenioId(), request.getComentarioEstatus(), request.getFechaEstatus());
    }

    @PostMapping("/")
    public ResponseEntity<WaterAgreementRestResponse> create(@RequestBody WaterAgreementDto request) {
        return waterAgreementService.create(request);
    }

}
