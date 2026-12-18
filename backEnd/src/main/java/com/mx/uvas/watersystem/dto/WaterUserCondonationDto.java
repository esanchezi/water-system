package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

@Data
public class WaterUserCondonationDto implements Serializable {
    private Integer condonacionId;
    private Integer anio;
    // ANIO_COMPLETO, MESES o MONTO
    private String tipo;
    private Integer meses;
    private Double monto;
    // CORTE, NEGOCIO_SIN_RENTA u OTRO
    private String motivo;
    private String observaciones;
    private LocalDate fecha;
    private Integer estatus;
}
