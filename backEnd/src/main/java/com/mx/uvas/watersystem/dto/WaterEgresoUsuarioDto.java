package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;

// Usuario ligado a un gasto (entrada y salida).
@Data
public class WaterEgresoUsuarioDto implements Serializable {
    private Integer aguaUsuarioId;
    private Integer noUsuario;
    private String nombre;
    private String motivo;   // CORTE | RECONEXION | REVISION | OTRO
    private Double monto;    // parte del gasto; si viene null se reparte en partes iguales
    private String nota;
}
