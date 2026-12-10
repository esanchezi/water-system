package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class WaterPuntoReferenciaDto implements Serializable {
    private Integer puntoId;
    private String tipo;
    private String nombre;
    private Double lat;
    private Double lng;
}
