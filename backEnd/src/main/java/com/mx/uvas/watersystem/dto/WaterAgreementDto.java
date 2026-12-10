package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.List;

@Data
public class WaterAgreementDto implements Serializable {
    private Integer aguaConvenioId;
    private Integer aguaUsuarioId;
    // Solo al cambiar estatus: nota que se agrega al comentario del convenio.
    private String comentarioEstatus;
    // Fecha del cambio de estatus (por default el día de hoy).
    private LocalDate fechaEstatus;
    private Integer noFolio;
    private Integer noUsuario;
    private String nombreUsuario;
    private String casaNoTexto;
    private String calleNombre;
    private LocalDate fecha;
    private String fechaStr;
    private String motivo;
    private String comentario;
    private Double adeudo;
    private LocalDate fechaCompromisoPago;
    private String fechaCompromisoPagoStr;
    private String origen;
    private Integer folioAvisoOrigen;
    // "PRIMERO" | "SEGUNDO" de la carta de origen (para saber si procede corte al incumplir).
    private String cartaOrigenTipo;
    private Integer cicloFolio;
    private Integer cicloNumero;
    // Solo al crear: carta de adeudo de la que nace este convenio (se liga y se cierra).
    private Integer avisoAdeudoId;

    // Seguimiento (solo lectura): recibos del usuario capturados después de la
    // fecha del convenio y cómo va frente a su fecha comprometida.
    private java.util.List<ReciboConvenioDto> recibosPosteriores;
    // Recibos ligados al convenio (el que lo originó o se le agregó).
    private java.util.List<ReciboConvenioDto> recibosLigados;
    private Double totalRecibosPosteriores;
    // SIN_COMPROMISO | VIGENTE | PAGO_EN_PLAZO | PAGO_TARDIO | INCUMPLIDO
    private String estadoSeguimiento;
    private String detalleSeguimiento;
    private Integer estatusConvenioId;
    private CatalogOptionsDto estatusConvenio;
    private List<WaterAgreementChargeDto> cargos;
    private Double montoCondonadoTotal;
}
