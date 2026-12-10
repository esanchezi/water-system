package com.mx.uvas.watersystem.utils;

import com.mx.uvas.watersystem.model.WaterHouseEntity;
import com.mx.uvas.watersystem.model.WaterUserEntity;

// Casa y calle de un usuario para mostrarlos en los listados ("2-D", "Geranio").
// La calle sale de la casa (catálogo) y, si el usuario no tiene casa con calle,
// del texto libre de su dirección.
public final class CasaCalleHelper {

    private CasaCalleHelper() {
    }

    // "2-D" / "2-I" / "2" -- vacío si no tiene casa.
    public static String casaTexto(WaterUserEntity u) {
        WaterHouseEntity casa = u != null ? u.getWaterHouse() : null;
        if (casa == null || casa.getCasaNo() == null) {
            return "";
        }
        String lado = casa.getLado();
        return lado != null && !lado.isBlank() ? casa.getCasaNo() + "-" + lado : String.valueOf(casa.getCasaNo());
    }

    public static String calle(WaterUserEntity u) {
        if (u == null) {
            return "";
        }
        WaterHouseEntity casa = u.getWaterHouse();
        if (casa != null && casa.getCatCalle() != null && casa.getCatCalle().getNombre() != null) {
            return casa.getCatCalle().getNombre();
        }
        if (u.getAddress() != null && u.getAddress().getCalle() != null) {
            return u.getAddress().getCalle();
        }
        return "";
    }
}
