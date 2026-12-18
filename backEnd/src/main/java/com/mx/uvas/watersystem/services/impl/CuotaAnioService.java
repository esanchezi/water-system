package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.CuotaAnioPendienteDto;
import com.mx.uvas.watersystem.model.FeeAmountEntity;
import com.mx.uvas.watersystem.model.FeeEntity;
import com.mx.uvas.watersystem.model.NivelCuotaMontoEntity;
import com.mx.uvas.watersystem.repositories.IFeeAmountRepository;
import com.mx.uvas.watersystem.repositories.IFeeRepository;
import com.mx.uvas.watersystem.repositories.INivelCuotaMontoRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserRepository;
import com.mx.uvas.watersystem.response.RestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.CurrentUserService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Apertura de ano: el adeudo, los avisos y el reporte de deudores buscan el
// monto de la cuota del ANO exacto (cuota_monto.vigencia). Si una cuota no
// tiene monto del ano nuevo, ese ano no genera adeudo. Aqui se listan las
// cuotas que se ocupan y todavia no tienen monto, y se les captura (o se
// mantiene el del ano anterior).
@Service
@AllArgsConstructor
@Slf4j
public class CuotaAnioService {

    private static final String LLAVE_NIVEL = "NIVEL_NEGOCIO:";

    private final IFeeRepository feeRepository;
    private final IFeeAmountRepository feeAmountRepository;
    private final IWaterUserRepository waterUserRepository;
    private final INivelCuotaMontoRepository nivelRepository;
    private final CurrentUserService currentUserService;

    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<CuotaAnioPendienteDto>> pendientes(Integer anio) {
        RestResponse<CuotaAnioPendienteDto> r = new RestResponse<>();
        try {
            Map<Integer, Long> usuariosPorCuota = new HashMap<>();
            for (Object[] fila : waterUserRepository.contarUsuariosPorCuota()) {
                usuariosPorCuota.put((Integer) fila[0], ((Number) fila[1]).longValue());
            }
            for (FeeEntity fee : feeRepository.findByEstatus(1)) {
                boolean esNivel = fee.getObservaciones() != null && fee.getObservaciones().startsWith(LLAVE_NIVEL);
                long usuarios = usuariosPorCuota.getOrDefault(fee.getCuotaId(), 0L);
                if (usuarios == 0 && !esNivel) continue; // cuota que nadie ocupa
                List<FeeAmountEntity> montos = fee.getFeeAmount() == null ? List.of()
                        : fee.getFeeAmount().stream().filter(m -> m.getEstatus() == null || m.getEstatus() == 1).toList();
                if (montos.stream().anyMatch(m -> anio.equals(m.getVigencia()))) continue; // ya tiene monto
                FeeAmountEntity ultimo = montos.stream()
                        .filter(m -> m.getVigencia() != null)
                        .max(Comparator.comparingInt(FeeAmountEntity::getVigencia)).orElse(null);
                CuotaAnioPendienteDto d = new CuotaAnioPendienteDto();
                d.setCuotaId(fee.getCuotaId());
                String tipo = fee.getUserType() != null ? fee.getUserType().getNombre() : "";
                String uso = fee.getUso() != null ? fee.getUso().getNombre() : "";
                d.setNombre((tipo + " - " + uso).trim());
                d.setUsuarios(usuarios);
                d.setEsNivel(esNivel);
                d.setUltimoAnio(ultimo == null ? null : ultimo.getVigencia());
                d.setUltimoMonto(ultimo == null ? null : ultimo.getCuota());
                r.getData().add(d);
            }
            r.getData().sort(Comparator.comparing(CuotaAnioPendienteDto::getNombre, String.CASE_INSENSITIVE_ORDER));
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Cuotas sin monto del " + anio);
        } catch (Exception e) {
            log.error("Error al consultar las cuotas pendientes del año", e);
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Error al consultar las cuotas");
        }
        return ResponseEntity.ok(r);
    }

    // items: [{cuotaId, monto}] con el monto ANUAL que aplica ese ano.
    @Transactional
    public ResponseEntity<RestResponse<Integer>> aplicar(Integer anio, List<Map<String, Object>> items) {
        RestResponse<Integer> r = new RestResponse<>();
        try {
            int creados = 0;
            LocalDateTime ahora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            for (Map<String, Object> it : items) {
                if (it.get("cuotaId") == null || it.get("monto") == null) continue;
                Integer cuotaId = ((Number) it.get("cuotaId")).intValue();
                int monto = (int) Math.round(((Number) it.get("monto")).doubleValue());
                FeeEntity fee = feeRepository.findById(cuotaId).orElse(null);
                if (fee == null || feeAmountRepository.findByFee_CuotaIdAndVigencia(cuotaId, anio).isPresent()) continue;
                feeAmountRepository.save(FeeAmountEntity.builder()
                        .fee(fee).cuota(monto).vigencia(anio).estatus(1)
                        .observaciones("Apertura de año " + anio)
                        .userIdAdd(currentUserService.getCurrentUserId()).dateAdd(ahora).build());
                creados++;
                // Cuota por nivel de local: el nivel de Cuota de negocios tambien toma el monto del ano.
                if (fee.getObservaciones() != null && fee.getObservaciones().startsWith(LLAVE_NIVEL)) {
                    String nivelNombre = fee.getObservaciones().substring(LLAVE_NIVEL.length());
                    actualizarNivel(nivelNombre, anio, monto / 12.0);
                }
            }
            r.getData().add(creados);
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Montos del " + anio + " guardados: " + creados);
        } catch (Exception e) {
            log.error("Error al aplicar los montos del año", e);
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Error al guardar los montos del año");
        }
        return ResponseEntity.ok(r);
    }

    private void actualizarNivel(String nivelNombre, int anio, double mensual) {
        List<NivelCuotaMontoEntity> todos = nivelRepository.findByEstatusOrderByVigenciaDescOrdenAsc(1);
        if (todos.stream().anyMatch(n -> n.getNivel() != null && nivelNombre.equals(n.getNivel().getNombre())
                && Integer.valueOf(anio).equals(n.getVigencia()))) return;
        todos.stream().filter(n -> n.getNivel() != null && nivelNombre.equals(n.getNivel().getNombre()))
                .findFirst() // el de vigencia mas reciente (la lista viene ordenada)
                .ifPresent(base -> nivelRepository.save(NivelCuotaMontoEntity.builder()
                        .nivel(base.getNivel()).orden(base.getOrden())
                        .montoMensual(mensual).vigencia(anio).estatus(1).build()));
    }
}
