package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class LecturaMedidorDto implements Serializable {
    private Integer lecturaMedidorId;
    private Integer aguaUsuarioId;
    private Integer noUsuario;
    private String nombreUsuario;
    private String domicilioToma;
    private LocalDate fechaLectura;
    private String lectura;
    private String noSerieMedidor;
    private String observaciones;
    // true si la lectura tiene foto (se baja aparte con /{id}/foto).
    private Boolean tieneFoto;
    private LocalDateTime dateAdd;

    // Consumo contra la lectura inmediata anterior POR FECHA de lectura (no
    // por orden de captura); si no hay lectura anterior, contra la lectura
    // inicial del Aviso de Instalación. Null si no hay contra qué comparar.
    private BigDecimal lecturaM3;
    private LocalDate fechaLecturaAnterior;
    private BigDecimal lecturaAnteriorM3;
    private BigDecimal consumoM3;
    // Consumo acumulado desde la instalación (lectura capturada - lectura inicial del Aviso de Instalación).
    private BigDecimal lecturaInicialM3;
    private BigDecimal consumoDesdeInicialM3;
    private Long diasDesdeAnterior;
    private BigDecimal consumoDiarioM3;
    // Aviso para revisar (lectura menor a la anterior, consumo diario muy alto); null si todo normal.
    private String alerta;
}
