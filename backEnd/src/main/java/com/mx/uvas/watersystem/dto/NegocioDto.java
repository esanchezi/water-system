package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

// Datos de cuota de un negocio (usuario con es_negocio = 1). Sirve de
// entrada para sugerir/guardar y de salida al consultar.
@Data
public class NegocioDto implements Serializable {
    private Integer negocioId;
    // Nombre o referencia del local.
    private String nombre;
    // Usuario responsable (opcional).
    private Integer aguaUsuarioId;
    private String usuarioNombre;
    // N° de usuario (una persona puede tener varios usuarios).
    private Integer usuarioNo;
    // DEBE | AL_CORRIENTE | BAJA | SIN_USUARIO (segun el adeudo del usuario responsable)
    private String estadoPago;
    private Double adeudoResponsable;
    private Integer casaId;
    // Para listados: calle y N de casa (ej. "Principal" / "1-D") y nombre del giro.
    private String calleNombre;
    private String casaTexto;
    // Para filtrar por calle/seccion y ordenar por casa.
    private Integer calleId;
    private Integer casaNo;
    private String lado;
    private String giroNombre;
    // TIENE_BANO_O_LLAVE | COMPARTE_USUARIO | NO_USA
    private String usoAgua;
    private Integer giroId;
    // true = local propio en la calle; false = se vende desde la misma casa.
    // Con usuario sale de su ficha; no cambia el nivel por sí solo.
    private Boolean tieneLocal;
    // RENTADO | USUARIO. Con usuario salen de su ficha (Es renta = RENTADO).
    private String tipoOcupacion;
    private Boolean abreDiario;
    // CHICO | GRANDE
    private String tamano;
    private Integer nivelSugeridoId;
    private Integer nivelAsignadoId;
    // Punto del local en el mapa; null = se ubica en la casa.
    private Double lat;
    private Double lng;
    private Double montoEspecial;
    private String motivoAjuste;
    private LocalDateTime fechaAlta;
    // Resultado calculado al consultar (cuota que toca hoy).
    private NegocioCuotaDto cuota;
}
