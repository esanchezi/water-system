package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class WaterProyectoDto implements Serializable {
    private Integer proyectoId;
    private String nombre;
    private String descripcion;
    private Boolean terminado;
}
