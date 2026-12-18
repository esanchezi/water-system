package com.mx.uvas.watersystem.services;

import com.mx.uvas.watersystem.dto.WaterUserCutDto;
import com.mx.uvas.watersystem.response.WaterUserCutRestResponse;
import org.springframework.http.ResponseEntity;

public interface IWaterUserCutService {

    ResponseEntity<WaterUserCutRestResponse> findByNoUser(Integer noUser);

    ResponseEntity<WaterUserCutRestResponse> create(Integer aguaUsuarioId, WaterUserCutDto dto);

    // Registra la fecha de reconexión: desde ese mes vuelve a calcularse la cuota.
    ResponseEntity<WaterUserCutRestResponse> reconnect(Integer corteId, WaterUserCutDto dto);

    ResponseEntity<WaterUserCutRestResponse> deactivate(Integer corteId);
}
