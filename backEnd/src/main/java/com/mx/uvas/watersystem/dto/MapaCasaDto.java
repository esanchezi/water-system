package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

// Una casa con coordenadas para el mapa de adeudos: rojo si algún usuario
// activo de la casa tiene adeudo de luz, verde si todos van al corriente.
@Data
public class MapaCasaDto implements Serializable {
    private Integer casaId;
    private String casaTexto;
    private String nombre;
    private String calle;
    private Integer calleId;
    private String lado;
    private BigDecimal lat;
    private BigDecimal lng;
    private Boolean debe;
    // DEBE | CORRIENTE | SIN_USUARIO (casa con coordenadas pero sin usuario registrado)
    private String estado;
    // true si la casa esta marcada como TERRENO (baldio sin toma) y no tiene usuarios registrados.
    private Boolean terreno;
    // true si algun usuario registrado de la casa tiene estatus de Comite de corte.
    private Boolean corte;
    // true si algun usuario registrado de la casa tiene marcado que NO tiene toma.
    private Boolean sinToma;
    // CASA | TERRENO (tipo de la casa en agua_casa)
    private String tipo;
    // Tiene usuarios y ninguno tiene toma (casa o terreno sin toma real)
    private Boolean sinTomaTotal;
    // Negocios con cuota registrada (agua_usuario_negocio) ligados a la casa.
    private Integer negocios = 0;
    // De esos, los que se ubican en la casa (sin punto propio en el mapa).
    private Integer negociosEnCasa = 0;
    // Foto mas reciente de la casa (agua_casa_foto), si existe.
    private Integer fotoActualId;
    private java.time.LocalDate fotoActualFecha;
    // Personas reportadas (preregistro) o usuarios propuestos (N usuario 0) sin alta.
    private List<Pendiente> pendientesRegistro = new ArrayList<>();
    private Double adeudoTotal;
    private List<Usuario> usuarios = new ArrayList<>();

    @Data
    public static class Usuario implements Serializable {
        private Integer aguaUsuarioId;
        private Integer noUsuario;
        private String nombre;
        private Integer personaId;
        private String estatusComite;
        private Boolean corte;
        // Usuario con estatus de Comite baja: no cuenta para el adeudo ni el color de la casa.
        private Boolean baja;
        private Boolean tieneToma;
        private Integer grupoId;
        private String grupoNombre;
        private Double adeudoTotal;
    }

    @Data
    public static class Pendiente implements Serializable {
        private String nombre;
        private String tipo; // PREREGISTRO | PROPUESTO
    }
}
