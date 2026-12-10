package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

// Una fila por usuario: estado de enterado de un aviso general (o, en la
// ficha del usuario, una fila por aviso).
@Data
public class AvisoGeneralEnteradoDto implements Serializable {
    private Integer aguaUsuarioId;
    private Integer noUsuario;
    private String nombre;
    private String estatusComite;
    private String casaNoTexto;
    private String calleNombre;
    private Integer avisoGeneralId;
    private String tituloAviso;
    private String asuntoAviso;
    private Boolean enterado;
    private Integer enteradoId;
    private LocalDate fechaEnterado;
    private Integer hojaNo;
    private Integer renglonNo;
    private String medio;
    private String comentario;
    private Integer folioRecibo;
    private String estado;
    private String motivoAnulacion;
}
