package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

// Registro de que un usuario se enteró de un aviso general: fecha, y el
// soporte (número de hoja y renglón de la hoja de firmas). Uno por usuario
// y aviso. Anular no borra: queda estado = ANULADO con su motivo.
@Entity
@Table(name = "agua_aviso_general_enterado",
        uniqueConstraints = @UniqueConstraint(columnNames = {"aviso_general_id", "usuario_id"}))
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class AvisoGeneralEnteradoEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950253003L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer enteradoId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "aviso_general_id", nullable = false)
    private AvisoGeneralEntity avisoGeneral;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private WaterUserEntity waterUser;

    private LocalDate fechaEnterado;
    // Soporte: hoja de firmas y renglón dentro de la hoja.
    private Integer hojaNo;
    private Integer renglonNo;
    // "HOJA_FIRMA" | "CARTA_ENTREGADA" | "WHATSAPP" | "OTRO"
    @Column(length = 20)
    private String medio;
    @Column(length = 500)
    private String comentario;
    // Folio del recibo con el que se entregó/enteró (opcional).
    private Integer folioRecibo;

    // "REGISTRADO" | "ANULADO"
    @Builder.Default
    @Column(length = 15)
    private String estado = "REGISTRADO";
    @Column(length = 500)
    private String motivoAnulacion;

    @Builder.Default
    private Integer estatus = 1;
    private Integer userIdAdd;
    private LocalDateTime dateAdd;
}
