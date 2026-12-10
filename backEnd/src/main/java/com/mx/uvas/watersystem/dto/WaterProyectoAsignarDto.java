package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

// proyectoId null o 0 = quitar el proyecto a esos gastos.
@Data
public class WaterProyectoAsignarDto implements Serializable {
    private Integer proyectoId;
    private List<Integer> egresoIds;
}
