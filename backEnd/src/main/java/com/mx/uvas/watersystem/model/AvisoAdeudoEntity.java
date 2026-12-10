package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import com.mx.uvas.watersystem.utils.enums.EstadoCarta;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

// Un aviso de adeudo (Primer/Segundo) ya generado e impreso para un
// usuario -- se guarda "congelado" (nombre, domicilio, periodos, adeudo
// tal como se imprimieron) además del folio consecutivo asignado, para
// llevar registro de qué se le entregó a cada quien sin depender de que
// los datos actuales del usuario sigan siendo los mismos después.
// adeudoTotal cubre el adeudo de Luz/CFE (concepto_id = 6) más el interés
// moratorio ya calculado; multaAcumulada es aparte (cargos manuales
// pendientes -- multa, corte/reconexión, aviso, válvulas). No incluye
// mantenimiento ni cooperaciones extraordinarias, tal como aclara la
// propia carta.
@Entity
@Table(name = "agua_aviso_adeudo")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class AvisoAdeudoEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950251801L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer avisoAdeudoId;

    // Consecutivo global (no por usuario) -- ver AvisoAdeudoService.
    private Integer folioNotificacion;

    // "PRIMERO" o "SEGUNDO".
    private String tipoAviso;

    // Snapshot de lo impreso, tal como se veía al momento de generar la
    // carta -- si el usuario se cambia de casa o corrige su nombre después,
    // el histórico sigue mostrando lo que realmente se le entregó.
    private String nombreUsuarioTitular;
    private Integer noCasa;
    // "2-D" / "2-I" -- noCasa + lado de la casa, para mostrar en el
    // historial igual que se imprimió en la carta.
    private String noCasaTexto;
    private String domicilioToma;
    private String periodosAdeudados;
    private Double adeudoTotal;
    // Suma de TODOS los cargos manuales activos pendientes (excepto
    // Mantenimiento de cajón) al momento de generar -- snapshot, ver
    // WaterUserChargeEntity / AdeudoLuzService.CONCEPTO_MANTENIMIENTO_NOMBRE.
    // 0.0 para personas sin usuario registrado.
    private Double multaAcumulada;
    private Integer noFolioUltimoPago;
    private LocalDateTime fechaUltimoPago;

    // Fecha completa en la que el usuario debía presentarse en el Comité
    // (día+mes+año elegidos al generar, ver AvisoAdeudoService.generar()) --
    // antes solo se usaba para imprimir el párrafo "Debe presentarse el día
    // ___" en el PDF (CartaAdeudoDatos.fechaPresentacion) pero no se
    // guardaba en el historial; se agrega aquí para poder mostrarla en el
    // acordeón "Cartas generadas" de la ficha de usuario.
    private LocalDate fechaPresentacion;
    // true = solo se conoce el MES de presentación (la carta se imprime con
    // el día en blanco y fechaPresentacion guarda el día 1 de ese mes). El
    // día real se captura al registrar la entrega. null/false = fecha completa.
    private Boolean diaPresentacionPendiente;

    // Convenio formal (agua_convenio) en el que terminó esta carta, cuando
    // resultadoAtencion = CONVENIO. Desde que existe, el seguimiento del
    // pago vive en el módulo de Convenios y la carta se considera cerrada.
    private Integer aguaConvenioId;

    // Convenio que el usuario INCUMPLIÓ y que originó esta carta (Primero o
    // Segundo generado desde Convenios). No es aguaConvenioId (ese cierra la
    // carta por convenio): aquí es la causa por la que se generó.
    private Integer convenioIncumplidoId;

    // Solo en el Segundo aviso de una persona SIN usuario en el sistema:
    // folio del Primer aviso del que viene (no hay usuario con qué ligarlos).
    private Integer folioAvisoOrigen;

    // Bitácora de cambios de fechaPresentacion (pedido de Ely, oct. 2026:
    // reprogramar cartas ya firmadas que no alcanzaron a entregarse). La
    // carta impresa conserva la fecha con la que se generó, así que se
    // guarda la fecha ORIGINAL (solo la primera vez que se cambia, nunca se
    // sobrescribe), cuándo/quién la cambió y por qué -- para poder
    // demostrar después qué decía el papel vs. cuál es la fecha vigente.
    private LocalDate fechaPresentacionOriginal;
    // Fecha NEGOCIADA con el usuario para presentarse (distinta de fechaPresentacion,
    // que es el día que pide el Comité). Se captura al registrar la entrega.
    private LocalDate fechaPresentacionAcordada;
    private LocalDateTime dateCambioFechaPresentacion;
    private Integer userIdCambioFechaPresentacion;
    @Column(length = 500)
    private String comentarioCambioFechaPresentacion;

    // Borrado lógico del registro (1 = existe). YA NO indica cancelación:
    // las cartas canceladas siguen con estatus = 1 y estadoCarta = CANCELADA.
    @Builder.Default
    private Integer estatus = 1;

    // Estado de la carta (ver EstadoCarta). Se mantiene solo: ver
    // recalcularEstado(), que corre antes de cada insert/update.
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_carta", length = 20)
    private EstadoCarta estadoCarta;
    private Integer userIdAdd;
    private LocalDateTime dateAdd;
    private Integer userIdCancela;
    private LocalDateTime dateCancela;
    // Motivo de la cancelación (opcional) -- pedido explícito de Ely: sobre
    // todo cuando se cancela porque la carta NO fue entregada/recibida (se
    // negaron, no encontraron a nadie, etc.), para no perder ese contexto
    // una vez que el aviso queda oculto del historial por default.
    @Column(length = 500)
    private String comentarioCancela;

    // Registro de entrega -- se llena cuando se marca la carta como
    // entregada, replicando los mismos datos que se capturan a mano en la
    // sección "RAZÓN DE NOTIFICACIÓN" de la carta física.
    private LocalDateTime fechaEntrega;
    // "TITULAR" | "OTRA_PERSONA" | "SE_NEGO" | "NO_ENCONTRADO" -- las 4
    // opciones de la carta física ("marcar lo que corresponda").
    private String tipoEntrega;
    // Solo aplica cuando tipoEntrega = OTRA_PERSONA.
    private String nombreReceptor;
    private String parentescoReceptor;
    private String nombreNotificador;
    private String nombreTestigo1;
    private String nombreTestigo2;
    @Column(length = 500)
    private String comentarioEntrega;

    // Se llena cuando, tras entregar la carta, ya se hizo el cobro (o se
    // atendió de otra forma) correspondiente -- mientras esté en null, el
    // sistema sigue alertando cada vez que se consulta al usuario. Ver
    // AvisoAdeudoService.pendientesDeAtencion()/marcarAtendida().
    private LocalDateTime fechaAtencion;
    private Integer userIdAtencion;
    // "PAGADO" | "CONDONADO" | "CONVENIO" | "OTRO" -- por qué se cerró el
    // seguimiento, para poder filtrar/contar (no solo saber que "ya se
    // atendió", sino cómo se resolvió).
    private String resultadoAtencion;
    // Detalle libre opcional, para aclarar el caso particular (ej. motivo
    // de la condonación) sin perder la categoría de resultadoAtencion.
    private String comentarioAtencion;
    // Folio del recibo (agua_recibo) que corresponde al pago que resolvió
    // este aviso -- solo referencia (no FK), para poder saltar directo al
    // recibo real desde el historial sin duplicar aquí el monto cobrado
    // (ese vive únicamente en el recibo). Ver AvisoAdeudoService.marcarAtendida(),
    // que valida que el folio exista antes de guardarlo.
    private Integer folioReciboVinculado;
    // Folio del convenio (agua_convenio) vinculado como referencia, si
    // aplica -- igual que folioReciboVinculado, es independiente de
    // resultadoAtencion: pueden ir ligados un recibo Y un convenio a la vez
    // (ej. el convenio cubre parte de la deuda y hay un recibo por el
    // resto). El backend valida que el folio exista antes de guardarlo.
    private Integer folioConvenioVinculado;
    // Solo cuando resultadoAtencion = CONVENIO: fecha en la que el usuario
    // se comprometió a pagar (obligatoria en ese caso). Mientras no venza,
    // AvisoAdeudoService pausa el Segundo aviso para este usuario (ya vino
    // a hacer un arreglo); si vence sin que se genere un aviso nuevo,
    // vuelve a requerirlo automáticamente -- no hace falta un convenio
    // formal del módulo de Convenios para esto, aunque uno también cuenta
    // si existe (ver enriquecerConUltimoAviso()).
    private LocalDate fechaCompromiso;

    @ManyToOne(fetch = FetchType.LAZY)
    // Null en las cartas de personas SIN usuario en el sistema (se guardan
    // igual, con su nombre en nombreUsuarioTitular, para no perder el folio).
    @JoinColumn(name = "usuario_id", nullable = true)
    private WaterUserEntity waterUser;

    // Cancelada: estado nuevo, o (registros viejos aún sin migrar) estatus = 0.
    public boolean estaCancelada() {
        return estadoCarta == EstadoCarta.CANCELADA || (estatus != null && estatus == 0);
    }

    // Deriva el estado a partir de los datos de la carta. CANCELADA y
    // SUPERADA se asignan explícitamente (cancelar / generar el Segundo) y
    // se respetan mientras la carta no tenga una atención registrada.
    public void recalcularEstado() {
        if (estaCancelada()) {
            estadoCarta = EstadoCarta.CANCELADA;
            return;
        }
        if (fechaAtencion != null) {
            String r = resultadoAtencion == null ? "" : resultadoAtencion;
            estadoCarta = switch (r) {
                case "PAGADO" -> EstadoCarta.PAGADA;
                case "CONDONADO" -> EstadoCarta.CONDONADA;
                case "CONVENIO" -> EstadoCarta.CONVENIO;
                default -> EstadoCarta.ATENDIDA;
            };
        } else if (estadoCarta == EstadoCarta.SUPERADA) {
            return;
        } else if (fechaEntrega != null) {
            estadoCarta = EstadoCarta.ENTREGADA;
        } else {
            estadoCarta = EstadoCarta.GENERADA;
        }
    }

    @PrePersist
    @PreUpdate
    void alGuardar() {
        recalcularEstado();
    }
}
