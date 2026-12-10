package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

// Relación informativa entre un egreso (gasto/línea de agua_egresos) y los
// usuarios a los que corresponde -- ej. el pago de $1,200 a Brandy por 3
// cortes se liga a los 3 usuarios, con motivo CORTE y $400 cada uno.
// Es solo referencia: NO afecta cargos, saldos, recibos ni los totales de
// egresos (que siguen sumando solo las cabeceras de vale).
@Entity
@Table(name = "agua_egreso_usuario")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class WaterEgresoUsuarioEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950254401L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer egresoUsuarioId;

    // CORTE | RECONEXION | REVISION | OTRO
    private String motivo;
    // Parte del monto del egreso que corresponde a este usuario.
    private Double monto;
    private String nota;

    @Builder.Default
    private Integer estatus = 1;
    private Integer userIdAdd;
    private LocalDateTime dateAdd;

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "egreso_id")
    private WaterEgresoEntity egreso;

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agua_usuario_id")
    private WaterUserEntity usuario;
}
