package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

// Lectura de medidor de agua de un usuario: fecha de la lectura, valor
// leído y foto del medidor como evidencia. La foto vive en disco (ver
// app.uploads.dir), aquí solo se guarda con qué nombre quedó. Un registro
// por lectura; "eliminar" es lógico (estatus = 0).
@Entity
@Table(name = "agua_lectura_medidor")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class LecturaMedidorEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950252301L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer lecturaMedidorId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private WaterUserEntity waterUser;

    private LocalDate fechaLectura;

    // Texto libre a propósito (puede traer ceros a la izquierda, ej.
    // "000123") -- se imprime/archiva tal cual se ve en el medidor.
    private String lectura;

    // Número de serie del medidor leído, opcional.
    private String noSerieMedidor;

    @Column(length = 500)
    private String observaciones;

    // Foto del medidor -- nombre único en disco, nombre original y tipo.
    private String fotoNombreArchivo;
    private String fotoNombreOriginal;
    private String fotoContentType;

    @Builder.Default
    private Integer estatus = 1;
    private Integer userIdAdd;
    private LocalDateTime dateAdd;
    private Integer userIdUpdate;
    private LocalDateTime dateUpdate;
}
