package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.AdeudoLuzUsuarioDto;
import com.mx.uvas.watersystem.dto.UsuarioAlertasCasaDto;
import com.mx.uvas.watersystem.model.PreregistroUsuarioEntity;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import com.mx.uvas.watersystem.repositories.IPreregistroUsuarioRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserRepository;
import com.mx.uvas.watersystem.response.RestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@AllArgsConstructor
@Slf4j
public class UsuarioAlertasService {

    private final IWaterUserRepository waterUserRepository;
    private final IPreregistroUsuarioRepository preregistroRepository;
    private final AdeudoLuzService adeudoLuzService;

    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<UsuarioAlertasCasaDto>> porUsuario(Integer aguaUsuarioId) {
        RestResponse<UsuarioAlertasCasaDto> r = new RestResponse<>();
        try {
            UsuarioAlertasCasaDto dto = new UsuarioAlertasCasaDto();
            WaterUserEntity u = waterUserRepository.findById(aguaUsuarioId).orElse(null);
            if (u != null && u.getWaterHouse() != null) {
                Integer casaId = u.getWaterHouse().getCasaId();

                List<Integer> otros = waterUserRepository.findByWaterHouse_CasaIdAndEstatus(casaId, 1).stream()
                        .filter(o -> !Objects.equals(o.getAguaUsuarioId(), aguaUsuarioId))
                        .filter(o -> o.getNoUsuario() != null && o.getNoUsuario() != 0)
                        .map(WaterUserEntity::getAguaUsuarioId).toList();
                if (!otros.isEmpty()) {
                    for (AdeudoLuzUsuarioDto a : adeudoLuzService.calcularParaUsuarios(otros)) {
                        if (a.getAdeudoTotal() != null && a.getAdeudoTotal() > 0) {
                            UsuarioAlertasCasaDto.UsuarioConAdeudo x = new UsuarioAlertasCasaDto.UsuarioConAdeudo();
                            x.setAguaUsuarioId(a.getAguaUsuarioId());
                            x.setNoUsuario(a.getNoUsuario());
                            x.setNombre(a.getNombreCompleto());
                            x.setAdeudoTotal(a.getAdeudoTotal());
                            dto.getUsuariosConAdeudo().add(x);
                        }
                    }
                }

                for (PreregistroUsuarioEntity p : preregistroRepository.findByWaterHouse_CasaIdOrderByFechaRegistroDesc(casaId)) {
                    if (Integer.valueOf(PreregistroUsuarioEntity.ESTATUS_PENDIENTE).equals(p.getEstatus())) {
                        UsuarioAlertasCasaDto.PreregistroPendiente x = new UsuarioAlertasCasaDto.PreregistroPendiente();
                        x.setPreregistroId(p.getPreregistroId());
                        x.setNombre(p.getNombre());
                        x.setTelefono(p.getTelefono());
                        x.setMotivoPendiente(p.getMotivoPendiente());
                        dto.getPreregistrosPendientes().add(x);
                    }
                }
            }
            r.getData().add(dto);
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Alertas consultadas");
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            log.error("Error al consultar alertas de usuario", e);
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Error al consultar alertas");
            return ResponseEntity.ok(r);
        }
    }
}
