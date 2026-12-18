package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// Lo que un usuario todavía debe hoy, para imprimirlo al pie del ticket de
// recibo: luz por año, mantenimiento y cargos/multas pendientes. El interés
// moratorio solo se informa (no se aplica con un pago, ver AdeudoLuzService).
@Data
public class SaldoPendienteDto implements Serializable {
    private Integer noUsuario;
    // año -> monto de luz pendiente (sin interés), ordenado por año.
    private Map<Integer, Double> luzPorAnio;
    private Double luzTotal = 0d;
    // año -> monto de mantenimiento (cooperación extraordinaria) pendiente.
    private Map<Integer, Double> mantenimientoPorAnio;
    private Double mantenimientoTotal = 0d;
    private List<CargoSaldo> cargos = new ArrayList<>();
    private Double cargosTotal = 0d;
    private Double interesMoratorio = 0d;
    // luz + mantenimiento + cargos (sin interés).
    private Double total = 0d;

    @Data
    public static class CargoSaldo implements Serializable {
        private String concepto;
        private String descripcion;
        private Double saldo;
    }
}
