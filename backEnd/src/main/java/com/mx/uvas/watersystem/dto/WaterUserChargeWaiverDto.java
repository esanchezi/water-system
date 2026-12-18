package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class WaterUserChargeWaiverDto implements Serializable {
    private Integer condonacionId;
    private Integer aguaUsuarioCargoId;
    // Si viene en null se condona todo el saldo pendiente del cargo.
    private Double monto;
    private String observaciones;
    private LocalDateTime fecha;
    private String fechaStr;
}
