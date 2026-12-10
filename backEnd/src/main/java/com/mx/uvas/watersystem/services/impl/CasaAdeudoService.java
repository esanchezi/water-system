package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.AdeudoLuzUsuarioDto;
import com.mx.uvas.watersystem.dto.CasaAdeudoDto;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import com.mx.uvas.watersystem.repositories.IWaterUserRepository;
import com.mx.uvas.watersystem.response.RestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Adeudo de luz de una casa: suma de sus usuarios registrados activos; los
// usuarios en baja se listan pero no suman (igual que en el mapa de casas).
@Service
@AllArgsConstructor
@Slf4j
public class CasaAdeudoService {

    private final IWaterUserRepository waterUserRepository;
    private final AdeudoLuzService adeudoLuzService;

    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<CasaAdeudoDto>> porCasa(Integer casaId) {
        RestResponse<CasaAdeudoDto> r = new RestResponse<>();
        try {
            CasaAdeudoDto dto = new CasaAdeudoDto();
            dto.setCasaId(casaId);
            List<WaterUserEntity> usuarios = waterUserRepository.findByWaterHouse_CasaIdAndEstatus(casaId, 1).stream()
                    .filter(u -> u.getNoUsuario() != null && u.getNoUsuario() != 0).toList();
            Map<Integer, AdeudoLuzUsuarioDto> adeudos = new HashMap<>();
            if (!usuarios.isEmpty()) {
                List<Integer> ids = usuarios.stream().map(WaterUserEntity::getAguaUsuarioId).toList();
                for (AdeudoLuzUsuarioDto a : adeudoLuzService.calcularParaUsuarios(ids)) {
                    adeudos.put(a.getAguaUsuarioId(), a);
                }
            }
            double total = 0;
            for (WaterUserEntity u : usuarios) {
                CasaAdeudoDto.Usuario x = new CasaAdeudoDto.Usuario();
                x.setAguaUsuarioId(u.getAguaUsuarioId());
                x.setNoUsuario(u.getNoUsuario());
                x.setNombre(u.getPerson() == null ? "" : java.util.stream.Stream.of(
                                u.getPerson().getNombre(), u.getPerson().getNombre2(), u.getPerson().getApp(), u.getPerson().getApm())
                        .filter(s -> s != null && !s.isBlank()).collect(java.util.stream.Collectors.joining(" ")));
                String est = u.getEstatusComite() != null ? u.getEstatusComite().getNombre() : null;
                x.setBaja(est != null && est.toLowerCase().contains("baja"));
                AdeudoLuzUsuarioDto a = adeudos.get(u.getAguaUsuarioId());
                double luz = a != null && a.getAdeudoTotal() != null ? a.getAdeudoTotal() : 0d;
                double cargos = a != null && a.getMultaAcumulada() != null ? a.getMultaAcumulada() : 0d;
                double mtto = a != null && a.getMantenimientoPendiente() != null ? a.getMantenimientoPendiente() : 0d;
                x.setLuz(luz);
                x.setCargos(cargos);
                x.setMantenimiento(mtto);
                x.setAdeudoTotal(luz + cargos + mtto);
                if (!Boolean.TRUE.equals(x.getBaja())) total += x.getAdeudoTotal();
                dto.getUsuarios().add(x);
            }
            dto.setAdeudoTotal(total);
            dto.setAlCorriente(total <= 0);
            r.getData().add(dto);
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Adeudo de la casa consultado");
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            log.error("Error al consultar el adeudo de la casa", e);
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Error al consultar el adeudo de la casa");
            return ResponseEntity.ok(r);
        }
    }
}
