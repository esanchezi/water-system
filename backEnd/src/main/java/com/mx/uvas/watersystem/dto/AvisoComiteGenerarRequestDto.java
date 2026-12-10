package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

// El Aviso del Comité se genera de a uno: cada caso lleva su propio asunto,
// motivo y resolución.
@Data
public class AvisoComiteGenerarRequestDto implements Serializable {
    private Integer aguaUsuarioId;
    private String asunto;
    private String motivo;
    private String resolucion;
    // Opcional: fecha límite para cumplir lo indicado.
    private LocalDate fechaLimite;
}
