package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import com.mx.uvas.watersystem.utils.enums.EstadoCarta;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

// Aviso del Comité (carta general): revisión de usuario, arreglos de toma,
// etc. Se puede generar varias veces por usuario. Lleva un "asunto" editable
// (se imprime como título), el motivo, la resolución/recomendación del
// Comité, un plazo opcional para cumplirla y, después, el resultado del
// seguimiento (cumplió / no cumplió -> procede corte o lo que aplique).
// No genera cargo. Folio propio, consecutivo e independiente del resto de
// avisos (mismo patrón que AvisoMedidorEntity). Entrega, firma y fotos igual
// que las demás cartas.
@Entity
@Table(name = "agua_aviso_comite")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class AvisoComiteEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950252101L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer avisoComiteId;

    // Consecutivo propio (no comparte secuencia con las demás cartas).
    private Integer folioNotificacion;

    // Snapshot de lo impreso.
    private String nombreUsuarioTitular;
    private Integer noCasa;
    private String noCasaTexto;
    private String domicilioToma;

    // Título que se imprime (ej. "Revisión de usuario", "Reparación de toma").
    private String asunto;
    @Column(length = 1000)
    private String motivo;
    @Column(length = 4000)
    private String resolucion;
    // Plazo opcional para cumplir lo indicado en la resolución.
    private LocalDate fechaLimite;

    // Seguimiento: null (pendiente) | "CUMPLIO" | "NO_CUMPLIO" | "OTRO"
    private String resultado;
    private LocalDateTime fechaResultado;
    @Column(length = 500)
    private String comentarioResultado;
    private Integer userIdResultado;

    // 1 = activo, 0 = cancelado (se oculta del historial por default, pero
    // se puede seguir consultando -- mismo patrón que el resto de avisos).
    @Builder.Default
    private Integer estatus = 1;

    // Estado de la carta (GENERADA / ENTREGADA / CANCELADA). La cancelación
    // YA NO usa estatus: este campo conserva la trazabilidad. Ver recalcularEstado().
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_carta", length = 20)
    private EstadoCarta estadoCarta;
    private Integer userIdAdd;
    private LocalDateTime dateAdd;
    private Integer userIdCancela;
    private LocalDateTime dateCancela;

    // Registro de entrega -- se llena cuando se marca el aviso como
    // entregado, replicando los mismos datos que se capturan a mano en la
    // sección "RAZÓN DE NOTIFICACIÓN" de la carta física (idéntico al resto
    // de los avisos del Comité).
    private LocalDateTime fechaEntrega;
    // "TITULAR" | "OTRA_PERSONA" | "SE_NEGO" | "NO_ENCONTRADO"
    private String tipoEntrega;
    private String nombreReceptor;
    private String parentescoReceptor;
    private String nombreNotificador;
    private String nombreTestigo1;
    private String nombreTestigo2;
    @Column(length = 500)
    private String comentarioEntrega;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private WaterUserEntity waterUser;

    public boolean estaCancelada() {
        return estadoCarta == EstadoCarta.CANCELADA || (estatus != null && estatus == 0);
    }

    public void recalcularEstado() {
        if (estaCancelada()) {
            estadoCarta = EstadoCarta.CANCELADA;
        } else {
            estadoCarta = fechaEntrega != null ? EstadoCarta.ENTREGADA : EstadoCarta.GENERADA;
        }
    }

    @PrePersist
    @PreUpdate
    void alGuardar() {
        recalcularEstado();
    }
}
