package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

// Una carta encontrada al buscar por folio -- de cualquier tipo.
@Data
public class CartaFolioDto implements Serializable {
    private String tipo;
    private Integer folio;
    private Integer aguaUsuarioId;
    private Integer noUsuario;
    private String nombre;
    private String domicilio;
    private LocalDateTime fechaGenerada;
    private Boolean cancelada;
    private Boolean entregada;
    private LocalDateTime fechaEntrega;
    private String tipoEntrega;
    private String nombreReceptor;
    private String nombreNotificador;
}
