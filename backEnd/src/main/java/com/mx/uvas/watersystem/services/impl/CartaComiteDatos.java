package com.mx.uvas.watersystem.services.impl;

import java.time.LocalDate;

// Todo lo que necesita el Aviso del Comité para imprimirse (folio ya asignado).
public record CartaComiteDatos(
        Integer folioNotificacion,
        // Ya trae el número de usuario al frente ("577 - Juan Pérez").
        String nombreUsuarioTitular,
        // "2-D" / "2-I" -- ya trae el lado de la casa cuando se conoce.
        String noCasa,
        String domicilioToma,
        String asunto,
        String motivo,
        String resolucion,
        LocalDate fechaLimite
) {
}
