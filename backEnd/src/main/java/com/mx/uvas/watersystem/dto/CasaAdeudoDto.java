package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

// Adeudo de luz de una casa (suma de sus usuarios registrados, sin los que
// estan en baja) para el encabezado del detalle de la casa.
@Data
public class CasaAdeudoDto implements Serializable {
    private Integer casaId;
    private Double adeudoTotal = 0d;
    private Boolean alCorriente = true;
    private List<Usuario> usuarios = new ArrayList<>();

    @Data
    public static class Usuario implements Serializable {
        private Integer aguaUsuarioId;
        private Integer noUsuario;
        private String nombre;
        private Double adeudoTotal;
        private Boolean baja;
    }
}
