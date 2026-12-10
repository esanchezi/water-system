package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

// Punto de referencia del mapa (escuela, pozo, templo, jardin...). Solo
// ubicacion para orientarse; no se relaciona con casas, usuarios ni cobros.
@Entity
@Table(name = "agua_punto_referencia")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class WaterPuntoReferenciaEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950256601L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer puntoId;

    // ESCUELA | POZO | TEMPLO | JARDIN
    private String tipo;
    private String nombre;
    private Double lat;
    private Double lng;
    @Builder.Default
    private Integer estatus = 1;
    private Integer userIdAdd;
    private LocalDateTime dateAdd;
}
