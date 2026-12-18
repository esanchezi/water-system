package com.mx.uvas.watersystem.model;

import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

// Condonación de la aportación de luz de un usuario en un año. No es un pago:
// el año queda como "condonado" (no como pagado) y no cuenta como ingreso.
//   tipo ANIO_COMPLETO -> se condona toda la cuota del año;
//   tipo MESES         -> se condonan "meses" mensualidades (cuota anual / 12 cada una);
//   tipo MONTO         -> se condona un monto fijo.
// motivo: CORTE, NEGOCIO_SIN_RENTA (negocio cuyo local no se renta) u OTRO.
@Entity
@Table(name = "agua_usuario_condonacion_luz")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class WaterUserCondonationEntity implements Serializable {

    public static final String ANIO_COMPLETO = "ANIO_COMPLETO";
    public static final String MESES = "MESES";
    public static final String MONTO = "MONTO";

    @Serial
    private static final long serialVersionUID = 1905122041950251208L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer condonacionId;
    private Integer anio;
    private String tipo;
    private Integer meses;
    private Double monto;
    private String motivo;
    private String observaciones;
    private LocalDate fecha;
    private Integer estatus;
    private Integer userIdAdd;
    private LocalDateTime dateAdd;
    private Integer userIdUpdate;
    private LocalDateTime dateUpdate;

    @JsonManagedReference
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "agua_usuario_id")
    private WaterUserEntity waterUser;
}
