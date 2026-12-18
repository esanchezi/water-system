package com.mx.uvas.watersystem.model;

import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

// Corte del servicio a un usuario. Desde el mes siguiente al corte y hasta el
// mes de la reconexión (o sin fin si aún no se reconecta) no se calcula cuota de
// luz: el año del corte se cobra proporcional a los meses transcurridos y la
// deuda anterior queda congelada. No se borra nada: es baja lógica (estatus).
@Entity
@Table(name = "agua_usuario_corte")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class WaterUserCutEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950251209L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer corteId;
    private LocalDate fechaCorte;
    private LocalDate fechaReconexion;
    private String motivo;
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
