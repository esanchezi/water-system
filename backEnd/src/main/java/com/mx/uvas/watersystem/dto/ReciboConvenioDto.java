package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

// Recibo capturado DESPUÉS de la fecha de un convenio -- para dar seguimiento
// a si el usuario pagó (ver WaterAgreementService.enriquecerSeguimiento()).
@Data
public class ReciboConvenioDto implements Serializable {
    private Integer noFolio;
    private LocalDate fecha;
    private Double total;
    private Boolean dentroDePlazo;
}
