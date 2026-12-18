package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.AdeudoLuzUsuarioDto;
import com.mx.uvas.watersystem.dto.SaldoPendienteDto;
import com.mx.uvas.watersystem.helpers.WaterHelper;
import com.mx.uvas.watersystem.model.WaterUserChargeEntity;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import com.mx.uvas.watersystem.repositories.IWaterUserChargeRepository;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

// Saldo pendiente de un usuario, para el pie del ticket. Reutiliza el cálculo
// de adeudo de luz/mantenimiento (AdeudoLuzService) y suma aparte los
// cargos/multas con saldo: ese servicio solo regresa multas cuando además hay
// adeudo de luz, y aquí también deben salir si es lo único que se debe.
@Service
@AllArgsConstructor
public class SaldoPendienteService {

    // Mismo concepto que AdeudoLuzService excluye de "multa acumulada": el
    // mantenimiento se informa en su propio renglón (mantenimientoPorAnio).
    private static final String CONCEPTO_MANTENIMIENTO_NOMBRE = "Mantenimiento de cajón";

    private final WaterHelper waterHelper;
    private final AdeudoLuzService adeudoLuzService;
    private final IWaterUserChargeRepository waterUserChargeRepository;

    @Transactional(readOnly = true)
    public SaldoPendienteDto porNoUsuario(Integer noUsuario) {
        WaterUserEntity user = waterHelper.getWaterUser(noUsuario);

        SaldoPendienteDto dto = new SaldoPendienteDto();
        dto.setNoUsuario(noUsuario);
        dto.setLuzPorAnio(new TreeMap<>());
        dto.setMantenimientoPorAnio(new TreeMap<>());

        List<AdeudoLuzUsuarioDto> adeudo = adeudoLuzService.calcularParaUsuarios(List.of(user.getAguaUsuarioId()));
        if (!adeudo.isEmpty()) {
            AdeudoLuzUsuarioDto a = adeudo.get(0);
            Map<Integer, Double> luz = a.getLuzPorAnio() != null ? a.getLuzPorAnio() : Map.of();
            dto.getLuzPorAnio().putAll(luz);
            dto.setLuzTotal(luz.values().stream().mapToDouble(Double::doubleValue).sum());
            if (a.getMantenimientoPorAnio() != null) {
                dto.getMantenimientoPorAnio().putAll(a.getMantenimientoPorAnio());
            }
            dto.setMantenimientoTotal(a.getMantenimientoPendiente() != null ? a.getMantenimientoPendiente() : 0d);
            dto.setInteresMoratorio(a.getInteresMoratorio() != null ? a.getInteresMoratorio() : 0d);
        }

        List<WaterUserChargeEntity> cargos = waterUserChargeRepository
                .findByEstatusAndWaterUser_AguaUsuarioIdIn(1, List.of(user.getAguaUsuarioId()));
        cargos.stream()
                .filter(c -> c.getSaldo() > 0)
                .filter(c -> c.getConcepto() == null || !CONCEPTO_MANTENIMIENTO_NOMBRE.equals(c.getConcepto().getNombre()))
                .sorted(Comparator
                        .comparing(WaterUserChargeEntity::getFecha, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(WaterUserChargeEntity::getAguaUsuarioCargoId, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(c -> {
                    SaldoPendienteDto.CargoSaldo s = new SaldoPendienteDto.CargoSaldo();
                    s.setConcepto(c.getConcepto() != null ? c.getConcepto().getNombre() : "Cargo");
                    s.setDescripcion(c.getDescripcion());
                    s.setSaldo(c.getSaldo());
                    dto.getCargos().add(s);
                });
        dto.setCargosTotal(dto.getCargos().stream().mapToDouble(SaldoPendienteDto.CargoSaldo::getSaldo).sum());

        dto.setTotal(dto.getLuzTotal() + dto.getMantenimientoTotal() + dto.getCargosTotal());
        return dto;
    }
}
