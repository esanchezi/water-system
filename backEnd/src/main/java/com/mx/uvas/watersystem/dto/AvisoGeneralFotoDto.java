package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class AvisoGeneralFotoDto implements Serializable {
    private Integer fotoId;
    private Integer hojaNo;
    private String nombreOriginal;
    private String contentType;
    private LocalDateTime dateAdd;
}
