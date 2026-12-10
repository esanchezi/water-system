package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

@Data
public class AvisoGeneralEnteradoRequestDto implements Serializable {
    // Se manda uno de los dos: el no. de usuario (captura de la hoja) o el id.
    private Integer noUsuario;
    private Integer aguaUsuarioId;
    private LocalDate fechaEnterado;
    private Integer hojaNo;
    private Integer renglonNo;
    private String medio;
    private String comentario;
    private Integer folioRecibo;
    // Solo al anular.
    private String motivoAnulacion;
}
