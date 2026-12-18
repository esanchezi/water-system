package com.mx.uvas.watersystem.services;

import com.mx.uvas.watersystem.dto.WaterUserCondonationDto;
import com.mx.uvas.watersystem.response.WaterUserCondonationRestResponse;
import org.springframework.http.ResponseEntity;

public interface IWaterUserCondonationService {

    ResponseEntity<WaterUserCondonationRestResponse> findByNoUser(Integer noUser);

    ResponseEntity<WaterUserCondonationRestResponse> create(Integer aguaUsuarioId, WaterUserCondonationDto dto);

    // Baja lógica (estatus = 0): la condonación deja de aplicarse, no se borra el registro.
    ResponseEntity<WaterUserCondonationRestResponse> deactivate(Integer condonacionId);
}
