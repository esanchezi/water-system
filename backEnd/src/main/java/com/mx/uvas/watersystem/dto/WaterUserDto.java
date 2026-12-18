package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class WaterUserDto implements Serializable {
    private Integer aguaUsuarioId;
    private Integer cuotaId;
    private Integer frecuenciaPagoId;
    private Integer estatusPagoId;
    private Integer estatusComiteId;
    private Integer estatusTomaId;
    private Integer noUsuario;
    private Integer casaNo;
    // "2-D" (N° de casa con lado) y calle, para mostrar en los listados.
    private String casaNoTexto;
    private String calleNombre;
    private Integer grupoId;
    private Boolean habitaDomicilio;
    private Boolean tieneToma;
    private Boolean inmuebleRenta;
    private Boolean inmuebleSinHabitar;
    private Boolean esNegocio;
    private Integer giroNegocioId;
    private String giroNegocioNombre;
    private Boolean tieneLocal;
    private Boolean localEnDomicilio;
    private Boolean localRentadoPorUsuario;
    private Integer tipoUsuarioId;
    private String tipoUsuarioNombre;
    private Boolean esTiendaAbarrotes;
    private Boolean negocioAtendidoPorUsuario;
    private Boolean negocioGrande;
    private String alias;
    private String email;
    private String observaciones;
    private FeeDto fee;
    private CatalogOptionsDto estatusPago;
    private CatalogOptionsDto estatusComite;
    private CatalogOptionsDto frecuenciaPago;
    private CatalogOptionsDto estatusToma;
    private PersonDto person;
    private AdressDto adress;
}
