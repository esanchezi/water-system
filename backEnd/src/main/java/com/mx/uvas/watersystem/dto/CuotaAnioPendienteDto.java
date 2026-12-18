package com.mx.uvas.watersystem.dto;

import lombok.Data;

// Una cuota que se ocupa y todavia no tiene monto para el ano que se abre.
@Data
public class CuotaAnioPendienteDto {
    private Integer cuotaId;
    // "Tipo - Uso" como en el desplegable de cuotas.
    private String nombre;
    // Usuarios vigentes que la tienen asignada.
    private long usuarios;
    // Ultimo monto capturado (anual) y su ano, para mantenerlo con un clic.
    private Integer ultimoAnio;
    private Integer ultimoMonto;
    // true si es una cuota por nivel de local (se mantiene sincronizada con Cuota de negocios).
    private boolean esNivel;
}
