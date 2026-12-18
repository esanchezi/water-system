package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;

// Resultado del cálculo de cuota de un negocio. "mensual/anual" es lo que
// toca cobrar (ya con el apoyo si corresponde); los escenarios permiten
// mostrar también lo que pagaría sin el apoyo.
@Data
public class NegocioCuotaDto implements Serializable {
    private boolean sinServicio;
    // Faltan respuestas para poder decidir (según las reglas del grupo).
    private boolean faltaInformacion;
    // El formulario debe preguntar frecuencia (abre diario) / tamaño.
    private boolean pideFrecuencia;
    private boolean pideTamano;

    private Integer grupoId;
    private String grupoNombre;

    private Integer nivelId;
    private String nivelNombre;
    private Integer nivelOrden;
    private boolean nivelEspecial;
    private Double mensual;
    private Double anual;

    // Escenarios (solo negocios del mismo usuario tienen diferencia): con el
    // apoyo (el que se cobra) y sin el apoyo (si cobranza lo retira).
    private Integer nivelConApoyoId;
    private String nivelConApoyoNombre;
    private Double mensualConApoyo;
    private Integer nivelSinApoyoId;
    private String nivelSinApoyoNombre;
    private Double mensualSinApoyo;

    // true si se está dando el apoyo de un nivel menos (negocio del mismo usuario).
    private boolean apoyoAplicado;
    // true si la cuota viene de un ajuste especial capturado (sin apoyo).
    private boolean cuotaEspecial;
    private String detalle;
}
