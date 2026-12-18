package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

@Data
public class WaterUserCutDto implements Serializable {
    private Integer corteId;
    private LocalDate fechaCorte;
    private LocalDate fechaReconexion;
    private String motivo;
    private Integer estatus;
}
