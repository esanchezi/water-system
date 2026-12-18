package com.mx.uvas.watersystem.dto;

import lombok.Data;

// Lo que el usuario ya dice de su negocio (el usuario es la fuente): el
// formulario del local lo muestra en lectura en vez de volver a preguntarlo.
@Data
public class NegocioBaseUsuarioDto {
    private Integer aguaUsuarioId;
    private Integer noUsuario;
    private String nombre;
    private boolean esNegocio;
    private Integer giroId;
    private String giroNombre;
    private String grupoNombre;
    // true = local en la calle; false = se vende desde la casa; null = sin capturar.
    private Boolean tieneLocal;
    private Boolean localEnDomicilio;
    // true si la ficha tiene "Habita domicilio": un local no se habita, no se puede ligar.
    private boolean habitaDomicilio;
    // RENTADO (Es renta marcado) | USUARIO.
    private String tipoOcupacion;
    // Si ya es responsable de otro local, para avisar antes de guardar.
    private Integer negocioIdExistente;
    private String negocioNombreExistente;
}
