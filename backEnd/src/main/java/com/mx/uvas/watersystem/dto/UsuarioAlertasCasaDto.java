package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

// Alertas al abrir la ficha de un usuario, relativas a su casa: otros
// usuarios de la misma casa con adeudo y personas reportadas (preregistro)
// que aún no se dan de alta.
@Data
public class UsuarioAlertasCasaDto implements Serializable {
    private List<UsuarioConAdeudo> usuariosConAdeudo = new ArrayList<>();
    private List<PreregistroPendiente> preregistrosPendientes = new ArrayList<>();

    @Data
    public static class UsuarioConAdeudo implements Serializable {
        private Integer aguaUsuarioId;
        private Integer noUsuario;
        private String nombre;
        private Double adeudoTotal;
    }

    @Data
    public static class PreregistroPendiente implements Serializable {
        private Integer preregistroId;
        private String nombre;
        private String telefono;
        private String motivoPendiente;
    }
}
