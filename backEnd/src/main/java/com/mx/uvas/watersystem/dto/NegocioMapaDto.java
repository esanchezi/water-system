package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;

// Punto de un negocio en el mapa de casas (solo los que tienen ubicacion propia).
@Data
public class NegocioMapaDto implements Serializable {
    private Integer negocioId;
    private Integer aguaUsuarioId;
    private Integer casaId;
    private Double lat;
    private Double lng;
    private String nombre;
    private String alias;
    private String giro;
    private String grupo;
    private String nivel;
    private Double mensual;
    private boolean sinServicio;
    // true = no tiene punto propio; se dibuja en la ubicacion de su casa.
    private boolean enCasa;
    private String estadoPago;
}
