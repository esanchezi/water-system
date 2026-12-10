package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

// Aviso general: un mismo comunicado para TODOS los usuarios (ej. "Reglas de
// cobro 2027"). Lleva su propio soporte (fotos de las hojas de firma de
// enterado) y, por usuario, el registro de quién ya se enteró (ver
// AvisoGeneralEnteradoEntity). "estatus" es solo borrado lógico y no se
// toca; el estado del aviso va en "estado".
@Entity
@Table(name = "agua_aviso_general")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class AvisoGeneralEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950253001L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer avisoGeneralId;

    private String titulo;
    // Asunto / resumen corto, es lo que se elige al registrar el enterado.
    @Column(length = 500)
    private String asunto;
    // Texto completo del aviso (opcional, referencia).
    @Column(length = 4000)
    private String texto;
    private LocalDate fechaEmision;

    // "ACTIVO" | "CERRADO" (cerrado = ya no se recaban más firmas).
    @Builder.Default
    @Column(length = 15)
    private String estado = "ACTIVO";

    @Builder.Default
    private Integer estatus = 1;
    private Integer userIdAdd;
    private LocalDateTime dateAdd;
    private Integer userIdUpdate;
    private LocalDateTime dateUpdate;
}
