package com.mx.uvas.watersystem.utils;

import com.mx.uvas.watersystem.model.WaterUserCondonationEntity;
import com.mx.uvas.watersystem.model.WaterUserCutEntity;

import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Cómo cambian los cortes y las condonaciones la cuota de luz de un usuario en
// un año (solo lectura; se arma una vez por cálculo, ver AjusteLuzService):
//   - mesesCobrables: 12 menos los meses de corte. Un corte suspende la cuota
//     desde el mes SIGUIENTE al corte (corte en abril = se cobra enero a abril)
//     y hasta el mes anterior a la reconexión (o sin fin si aún no hay).
//   - condonado: lo condonado ese año, sobre la cuota anual completa.
public class AjustesLuz {

    private final Map<Integer, List<WaterUserCutEntity>> cortes;
    private final Map<Integer, List<WaterUserCondonationEntity>> condonaciones;

    public AjustesLuz(Map<Integer, List<WaterUserCutEntity>> cortes,
                      Map<Integer, List<WaterUserCondonationEntity>> condonaciones) {
        this.cortes = cortes;
        this.condonaciones = condonaciones;
    }

    public static AjustesLuz vacio() {
        return new AjustesLuz(new HashMap<>(), new HashMap<>());
    }

    public int mesesCobrables(Integer usuarioId, int anio) {
        List<WaterUserCutEntity> delUsuario = cortes.get(usuarioId);
        if (delUsuario == null || delUsuario.isEmpty()) return 12;
        int cobrables = 0;
        for (int mes = 1; mes <= 12; mes++) {
            if (!suspendido(delUsuario, YearMonth.of(anio, mes))) cobrables++;
        }
        return cobrables;
    }

    private boolean suspendido(List<WaterUserCutEntity> delUsuario, YearMonth mes) {
        for (WaterUserCutEntity c : delUsuario) {
            if (c.getFechaCorte() == null) continue;
            boolean despuesDelCorte = mes.isAfter(YearMonth.from(c.getFechaCorte()));
            boolean antesDeReconexion = c.getFechaReconexion() == null
                    || mes.isBefore(YearMonth.from(c.getFechaReconexion()));
            if (despuesDelCorte && antesDeReconexion) return true;
        }
        return false;
    }

    public double condonado(Integer usuarioId, int anio, double cuotaAnual) {
        double total = 0d;
        for (WaterUserCondonationEntity c : condonaciones.getOrDefault(usuarioId, List.of())) {
            if (c.getAnio() == null || c.getAnio() != anio) continue;
            switch (c.getTipo() == null ? "" : c.getTipo()) {
                case WaterUserCondonationEntity.ANIO_COMPLETO -> total += cuotaAnual;
                case WaterUserCondonationEntity.MESES ->
                        total += cuotaAnual / 12d * (c.getMeses() != null ? c.getMeses() : 0);
                case WaterUserCondonationEntity.MONTO -> total += c.getMonto() != null ? c.getMonto() : 0d;
                default -> { }
            }
        }
        return total;
    }

    // true si ese año tiene corte o condonación (la cuota ya no es la anual de lista).
    public boolean tieneAjuste(Integer usuarioId, int anio) {
        if (mesesCobrables(usuarioId, anio) != 12) return true;
        return condonaciones.getOrDefault(usuarioId, List.of()).stream()
                .anyMatch(c -> c.getAnio() != null && c.getAnio() == anio);
    }
}
