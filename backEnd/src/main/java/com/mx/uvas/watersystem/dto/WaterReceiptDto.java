package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.List;

@Data
public class WaterReceiptDto implements Serializable {
    private Integer aguaReciboId;
    private Integer noFolio;
    private LocalDate fecha;
    private String observaciones;
    private String concepto;
    private Double total;
    private Integer usuarioId;
    private Integer conceptoId;
    private String fechaStr;
    private List<WaterReceiptPaymentDto> waterReceiptPayment;
    private WaterUserDto waterUser;
    private List<Integer> aniosPagados;
    // Convenio ligado al recibo (se devuelve al consultar; al guardar puede
    // venir uno existente al que se agrega el recibo).
    private Integer aguaConvenioId;
    // Solo al guardar: texto del acuerdo hecho al cobrar este recibo (queda
    // en el comentario del convenio), si se crea uno nuevo, y su fecha
    // comprometida opcional.
    private String convenioComentario;
    private Boolean crearConvenio;
    // Carta de adeudo a la que se liga el convenio del recibo (opcional).
    private Integer avisoAdeudoIdConvenio;
    private LocalDate convenioFechaCompromiso;
    // Adeudo del convenio (opcional; si no viene se calcula).
    private Double convenioAdeudo;
    // Solo lectura: cargos del usuario a los que se aplicó este recibo.
    private List<CargoAplicadoDto> cargosAplicados;
}
