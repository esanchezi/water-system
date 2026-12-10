package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

// Una fila de la lista completa de gastos: cada linea de cada vale, los gastos
// aun pendientes de vale y los vales historicos de un solo pago (sin lineas).
@Data
public class WaterEgresoGastoListaDto implements Serializable {
    private Integer aguaEgresosId;
    private LocalDate fechaPago;
    private Integer conceptoId;
    private String conceptoNombre;
    private Integer personaId;
    private Integer tipoComprobanteId;
    private String proveedor;
    private String personaNombre;
    private String descripcion;
    private String tipoComprobanteNombre;
    private Double monto;
    // PENDIENTE (sin vale) | EN_VALE | VALE_DIRECTO (vale de un solo pago sin lineas)
    private String situacion;
    private Integer proyectoId;
    private String proyectoNombre;
    private Integer valeId;
    private String valeFolio;
    private String valeDescripcion;
    private String valeProveedor;
    private List<WaterEgresoUsuarioDto> usuarios = new ArrayList<>();
}
