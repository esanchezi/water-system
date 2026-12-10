package com.mx.uvas.watersystem.services;

import com.mx.uvas.watersystem.dto.WaterAgreementDto;
import com.mx.uvas.watersystem.response.WaterAgreementRestResponse;
import org.springframework.http.ResponseEntity;

public interface IWaterAgreementService {

    ResponseEntity<WaterAgreementRestResponse> findAll();

    ResponseEntity<WaterAgreementRestResponse> findByNoUser(Integer noUser);

    ResponseEntity<WaterAgreementRestResponse> create(WaterAgreementDto request);

    // Cambia el estatus manual del convenio (Activo / Cumplido / Incumplido / Cancelado...).
    ResponseEntity<WaterAgreementRestResponse> actualizar(Integer aguaConvenioId, com.mx.uvas.watersystem.dto.WaterAgreementDto request);

    ResponseEntity<WaterAgreementRestResponse> cambiarEstatus(Integer aguaConvenioId, Integer estatusConvenioId, String comentario, java.time.LocalDate fechaEstatus);

}
