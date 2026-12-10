package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

// Proyecto u obra (caja de valvulas, cambio de red, desasolve del pozo...) al
// que se pueden asignar gastos (agua_egresos.proyecto_id). Es solo agrupacion
// informativa: NO afecta vales, totales ni saldos.
@Entity
@Table(name = "agua_proyecto")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class WaterProyectoEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950255501L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer proyectoId;

    private String nombre;
    private String descripcion;
    @Builder.Default
    private Boolean terminado = false;
    @Builder.Default
    private Integer estatus = 1;
    private Integer userIdAdd;
    private LocalDateTime dateAdd;
}
