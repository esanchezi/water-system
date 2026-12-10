package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

@Data
public class AvisoGeneralRequestDto implements Serializable {
    private String titulo;
    private String asunto;
    private String texto;
    private LocalDate fechaEmision;
    // "ACTIVO" | "CERRADO" (opcional al editar)
    private String estado;
}
