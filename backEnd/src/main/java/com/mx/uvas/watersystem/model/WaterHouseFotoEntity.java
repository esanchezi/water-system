package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

// Foto física de una casa, con historial: cada foto guarda cuándo se tomó
// (fechaFoto). La más reciente es la "actual"; las anteriores quedan como
// historial. Nunca se borran: se cancelan (estatus 0). El archivo vive en
// disco (app.uploads.dir), igual que las fotos de las cartas.
@Entity
@Table(name = "agua_casa_foto")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class WaterHouseFotoEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950253301L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer fotoId;

    private String nombreArchivo;
    private String nombreOriginal;
    private String contentType;

    // Fecha en que se tomó la foto (no la de captura).
    private LocalDate fechaFoto;
    private String nota;

    @Builder.Default
    private Integer estatus = 1;
    private Integer userIdAdd;
    private LocalDateTime dateAdd;

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "casa_id", nullable = false)
    private WaterHouseEntity waterHouse;
}
