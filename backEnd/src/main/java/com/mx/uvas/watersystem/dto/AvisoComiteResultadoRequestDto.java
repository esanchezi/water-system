package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;

// Seguimiento: "CUMPLIO" | "NO_CUMPLIO" | "OTRO" (+ comentario opcional).
@Data
public class AvisoComiteResultadoRequestDto implements Serializable {
    private String resultado;
    private String comentario;
}
