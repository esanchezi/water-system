package com.mx.uvas.watersystem.model;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

// Condonación directa de un cargo (sin convenio): baja el saldo igual que un
// abono, pero no es ingreso ni lleva recibo. Las observaciones son
// obligatorias para dejar constancia de por qué se perdonó.
@Entity
@Table(name = "agua_usuario_cargo_condonacion")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class WaterUserChargeWaiverEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 4120937718850012331L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer condonacionId;
    private Double monto;
    private String observaciones;
    private LocalDateTime fecha;
    private Integer estatus;
    private Integer userIdAdd;
    private LocalDateTime dateAdd;
    private Integer userIdUpdate;
    private LocalDateTime dateUpdate;

    @JsonBackReference
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "agua_usuario_cargo_id", nullable = false)
    private WaterUserChargeEntity cargo;
}
