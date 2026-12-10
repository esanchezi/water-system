package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

// Foto de una hoja de firmas de enterado de un aviso general. Mismo patrón
// que las demás fotos: el archivo vive en disco (app.uploads.dir), aquí solo
// la referencia y el número de hoja.
@Entity
@Table(name = "agua_aviso_general_foto")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class AvisoGeneralFotoEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950253002L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer fotoId;

    private String nombreArchivo;
    private String nombreOriginal;
    private String contentType;
    // Número de la hoja de firmas que muestra la foto.
    private Integer hojaNo;

    @Builder.Default
    private Integer estatus = 1;
    private LocalDateTime dateAdd;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "aviso_general_id", nullable = false)
    private AvisoGeneralEntity avisoGeneral;
}
