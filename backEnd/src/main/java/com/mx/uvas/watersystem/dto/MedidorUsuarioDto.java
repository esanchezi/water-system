package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

// Un medidor instalado a un usuario (viene de su Aviso de Instalación de
// Medidor) junto con su última lectura capturada.
@Data
public class MedidorUsuarioDto implements Serializable {
    private Integer aguaUsuarioId;
    private Integer noUsuario;
    private String nombreUsuario;
    private String domicilioToma;
    private Integer folioAvisoMedidor;
    private LocalDate fechaInstalacion;
    private String noSerieMedidor;
    private String lecturaInicial;
    private String ultimaLectura;
    private LocalDate fechaUltimaLectura;
    private Integer totalLecturas;
}
