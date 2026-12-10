package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class WaterHouseFotoDto implements Serializable {
    private Integer fotoId;
    private Integer casaId;
    private String nombreOriginal;
    private LocalDate fechaFoto;
    private String nota;
    private LocalDateTime dateAdd;
}
