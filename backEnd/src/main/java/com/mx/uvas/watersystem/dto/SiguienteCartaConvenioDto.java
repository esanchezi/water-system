package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;

// Qué carta procede generar a partir de un convenio incumplido.
@Data
public class SiguienteCartaConvenioDto implements Serializable {
    private Integer aguaUsuarioId;
    // "PRIMERO" | "SEGUNDO" | null si no procede otra carta
    private String tipoAviso;
    // Folio de la carta anterior (en la que se basa), si aplica.
    private Integer folioBase;
    // Explicación en lenguaje llano (por qué esa carta, o por qué no procede).
    private String mensaje;
}
