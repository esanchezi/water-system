package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

@Data
public class WaterHouseDto implements Serializable {

    private Integer casaId;
    private Integer calleId;
    private Integer casaNo;
    private String nombre;
    private String calle;
    private String lado;
    private String tipo;
    private Boolean sinToma;
    private String svPano;
    private Double svHeading;
    private Double svPitch;
    private Double svZoom;
    private BigDecimal lat;
    private BigDecimal lng;
    private String observaciones;

    private List<WaterUserDto> listWaterUser;
}
