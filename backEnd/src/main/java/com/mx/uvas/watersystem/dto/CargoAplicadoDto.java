package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;

// A qué cargo formal del usuario (Aviso, Mantenimiento, Multa...) se aplicó
// dinero de un recibo -- solo lectura, para el detalle del listado de recibos.
@Data
public class CargoAplicadoDto implements Serializable {
    private Integer aguaUsuarioCargoId;
    private String concepto;
    private String descripcion;
    private Double montoAplicado;
    // Línea del recibo (agua_recibo_pago) con la que se liquidó; null en abonos viejos sin ligar.
    private Integer reciboPagoId;
}
