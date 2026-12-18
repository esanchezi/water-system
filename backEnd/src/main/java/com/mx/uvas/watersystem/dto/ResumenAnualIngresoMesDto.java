package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.Map;

// Ingresos de un mes separados por concepto de cobro (Aportación de luz,
// Mtto red, Proceso de cobranza, Multa por corte...). Llave = nombre del
// concepto. total = suma de los montos = efectivo + recibosCaja del mes en
// ResumenAnualMesDto.
@Data
public class ResumenAnualIngresoMesDto implements Serializable {
    private Integer mes;
    private String mesNombre;
    private Map<String, Double> montos;
    private Double total;
}
