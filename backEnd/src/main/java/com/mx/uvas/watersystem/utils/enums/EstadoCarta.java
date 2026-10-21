package com.mx.uvas.watersystem.utils.enums;

// Estado de una carta de adeudo (campo estado_carta de agua_aviso_adeudo).
// El campo "estatus" (1/0) NO se usa para esto: queda como borrado lógico
// del registro y las cartas canceladas conservan estatus = 1 para no perder
// su trazabilidad en el sistema.
public enum EstadoCarta {
    GENERADA,    // impresa, aún sin entregar
    ENTREGADA,   // ya se entregó (o se intentó: ver tipoEntrega), sin cobro/atención todavía
    PAGADA,      // atendida con pago
    CONDONADA,   // atendida con condonación
    CONVENIO,    // atendida con convenio
    ATENDIDA,    // atendida por otra vía (resultado OTRO)
    SUPERADA,    // ya se generó un Segundo aviso posterior
    CANCELADA    // cancelada (conserva motivo, fecha y usuario)
}
