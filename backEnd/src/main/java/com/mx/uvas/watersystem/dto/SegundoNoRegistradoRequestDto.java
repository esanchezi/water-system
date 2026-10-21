package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

// Datos para generar el Segundo aviso de una persona sin usuario en el sistema.
@Data
public class SegundoNoRegistradoRequestDto implements Serializable {
    private LocalDate fechaPresentacion;
}
