package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

// Un gasto con los usuarios a los que se ligó (reporte de egresos por usuario).
@Data
public class WaterEgresoRelacionadoDto implements Serializable {
    private Integer aguaEgresosId;
    private LocalDate fechaPago;
    private String conceptoNombre;
    private String proveedor;
    private String personaNombre;
    private String descripcion;
    private String noFolio;       // folio del vale al que pertenece, si ya se emitio
    private Double monto;
    private List<WaterEgresoUsuarioDto> usuarios = new ArrayList<>();
}
