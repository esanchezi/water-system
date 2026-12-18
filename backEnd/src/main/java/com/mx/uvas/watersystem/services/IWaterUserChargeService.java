package com.mx.uvas.watersystem.services;

import com.mx.uvas.watersystem.dto.WaterUserChargeDto;
import com.mx.uvas.watersystem.dto.WaterUserChargePaymentDto;
import com.mx.uvas.watersystem.dto.WaterUserChargeWaiverDto;
import com.mx.uvas.watersystem.response.WaterUserChargeRestResponse;
import org.springframework.http.ResponseEntity;

public interface IWaterUserChargeService {

    ResponseEntity<WaterUserChargeRestResponse> findByNoUser(Integer noUser);

    ResponseEntity<WaterUserChargeRestResponse> findPendientesByNoUser(Integer noUser);

    ResponseEntity<WaterUserChargeRestResponse> create(WaterUserChargeDto request);

    // Registra un abono (parcial o total) de un cargo, ligado a un recibo.
    ResponseEntity<WaterUserChargeRestResponse> addPayment(Integer aguaUsuarioCargoId, WaterUserChargePaymentDto request);

    // Condona (total o parcialmente) el saldo de un cargo, con observaciones.
    ResponseEntity<WaterUserChargeRestResponse> addWaiver(Integer aguaUsuarioCargoId, WaterUserChargeWaiverDto request);

    // Cancela una condonación directa (baja lógica) para que el saldo regrese.
    ResponseEntity<WaterUserChargeRestResponse> deactivateWaiver(Integer condonacionId);

    // Todos los cargos (multas, recargos, etc.) de todos los usuarios de un
    // grupo -- para verlos juntos sin entrar usuario por usuario.
    ResponseEntity<WaterUserChargeRestResponse> findByGrupoId(Integer grupoId);

}
