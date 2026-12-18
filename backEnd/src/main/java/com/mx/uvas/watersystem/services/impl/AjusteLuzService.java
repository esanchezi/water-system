package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.model.WaterUserCondonationEntity;
import com.mx.uvas.watersystem.model.WaterUserCutEntity;
import com.mx.uvas.watersystem.repositories.IWaterUserCondonationRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserCutRepository;
import com.mx.uvas.watersystem.utils.AjustesLuz;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

// Carga de una sola vez (dos consultas) los cortes y condonaciones activos de un
// grupo de usuarios, para que el cálculo del adeudo no consulte por usuario.
@Service
@AllArgsConstructor
public class AjusteLuzService {

    private final IWaterUserCutRepository cutRepository;
    private final IWaterUserCondonationRepository condonationRepository;

    public AjustesLuz cargar(Collection<Integer> usuarioIds) {
        if (usuarioIds == null || usuarioIds.isEmpty()) return AjustesLuz.vacio();
        List<WaterUserCutEntity> cortes = cutRepository.findActivosByUsuarios(usuarioIds);
        List<WaterUserCondonationEntity> condonaciones = condonationRepository.findActivasByUsuarios(usuarioIds);
        return new AjustesLuz(
                cortes.stream().collect(Collectors.groupingBy(c -> c.getWaterUser().getAguaUsuarioId())),
                condonaciones.stream().collect(Collectors.groupingBy(c -> c.getWaterUser().getAguaUsuarioId())));
    }
}
