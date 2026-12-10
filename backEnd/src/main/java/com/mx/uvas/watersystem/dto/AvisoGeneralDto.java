package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

@Data
public class AvisoGeneralDto implements Serializable {
    private Integer avisoGeneralId;
    private String titulo;
    private String asunto;
    private String texto;
    private LocalDate fechaEmision;
    private String estado;
    // Solo en el listado: cuántos usuarios activos ya se enteraron / total.
    private Long totalEnterados;
    private Long totalUsuarios;
    private Long totalFotos;
}
