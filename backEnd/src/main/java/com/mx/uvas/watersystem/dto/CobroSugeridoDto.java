package com.mx.uvas.watersystem.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

// Reparto sugerido de un pago según la prelación del Art. 22 Bis: multas
// (de la más vieja a la más nueva), mantenimiento y luz (año por año, del más
// viejo al más nuevo). Lo que sobra se aplica como adelanto de la luz de los
// años siguientes.
@Data
public class CobroSugeridoDto implements Serializable {

    public static final String MULTA = "MULTA";
    public static final String MANTENIMIENTO = "MANTENIMIENTO";
    public static final String LUZ = "LUZ";
    public static final String LUZ_ADELANTO = "LUZ_ADELANTO";

    public static final String COMPLETO = "COMPLETO";
    public static final String PARCIAL = "PARCIAL";
    public static final String PENDIENTE = "PENDIENTE";

    private Integer noUsuario;
    // Monto que se está repartiendo (null si solo se consultó lo adeudado).
    private Double monto;
    // Suma de todas las partidas pendientes (sin interés moratorio).
    private Double totalAdeudado = 0d;
    // Informativo: no se aplica con un pago (hoy no se guarda como cargo).
    private Double interesMoratorio = 0d;
    private Double aplicadoTotal = 0d;
    // Lo que no se pudo aplicar a nada (debería ser 0 mientras exista luz futura).
    private Double sobrante = 0d;
    private List<PartidaCobro> partidas = new ArrayList<>();

    @Data
    public static class PartidaCobro implements Serializable {
        // MULTA | MANTENIMIENTO | LUZ | LUZ_ADELANTO
        private String tipo;
        private String concepto;
        private String descripcion;
        private Integer anio;
        // Cargo (multa) que se liquida; null en mantenimiento y luz.
        private Integer cargoId;
        // Catálogo de opciones que lleva la línea del recibo.
        private Integer conceptoId;
        private Double pendiente;
        // Solo en luz: cuota anual del año y lo que ya se había pagado de ella
        // antes de este pago (null si la cuota del año no está dada de alta);
        // con eso se sabe qué meses cubre este pago.
        private Double cuotaAnual;
        private Double pagadoAntes;
        private Double aplicado = 0d;
        // COMPLETO | PARCIAL | PENDIENTE
        private String estado = CobroSugeridoDto.PENDIENTE;
    }
}
