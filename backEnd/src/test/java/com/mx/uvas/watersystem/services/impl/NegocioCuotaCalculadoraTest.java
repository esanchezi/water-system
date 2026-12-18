package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.NegocioCuotaDto;
import com.mx.uvas.watersystem.model.CatalogOptionsEntity;
import com.mx.uvas.watersystem.model.NivelCuotaMontoEntity;
import com.mx.uvas.watersystem.model.ReglaNivelNegocioEntity;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NegocioCuotaCalculadoraTest {

    private final NegocioCuotaCalculadora calc = new NegocioCuotaCalculadora();

    private static int seq = 1;
    private static CatalogOptionsEntity op(String nombre) {
        return CatalogOptionsEntity.builder().catalogoOpcionesId(seq++).nombre(nombre).build();
    }

    private final CatalogOptionsEntity bajo = op("BAJO"), medio = op("MEDIO"), comida = op("COMIDA"),
            alto = op("ALTO_CONSUMO"), especial = op("ESPECIAL");
    private final CatalogOptionsEntity n0 = op("0"), n1 = op("1"), n2 = op("2"), n3 = op("3"),
            n4 = op("4"), n5 = op("5"), nE = op("E");

    private final List<NivelCuotaMontoEntity> montos = List.of(
            m(n0, 0, 0d), m(n1, 1, 25d), m(n2, 2, 35d), m(n3, 3, 50d),
            m(n4, 4, 100d), m(n5, 5, 150d), m(nE, null, null));

    private final List<ReglaNivelNegocioEntity> reglas = new ArrayList<>(List.of(
            r(bajo, "NO_APLICA", "NO_APLICA", n1, n0),
            r(medio, "NO_APLICA", "NO_APLICA", n2, n1),
            r(comida, "NO_DIARIO", "NO_APLICA", n1, n1),
            r(comida, "DIARIO", "CHICO", n2, n1),
            r(comida, "DIARIO", "GRANDE", n3, n2),
            r(alto, "NO_APLICA", "CHICO", n4, n4),
            r(alto, "NO_APLICA", "GRANDE", n5, n5),
            r(especial, "NO_APLICA", "NO_APLICA", nE, nE)));

    private static NivelCuotaMontoEntity m(CatalogOptionsEntity n, Integer orden, Double monto) {
        return NivelCuotaMontoEntity.builder().nivel(n).orden(orden).montoMensual(monto).vigencia(2026).build();
    }

    private static ReglaNivelNegocioEntity r(CatalogOptionsEntity g, String f, String t,
                                             CatalogOptionsEntity rentado, CatalogOptionsEntity usuario) {
        return ReglaNivelNegocioEntity.builder().grupo(g).frecuencia(f).tamano(t)
                .nivelRentado(rentado).nivelUsuario(usuario).build();
    }

    private NegocioCuotaDto c(CatalogOptionsEntity g, String ocup, Boolean diario, String tam) {
        return calc.calcular("TIENE_BANO_O_LLAVE", g, ocup, diario, tam, reglas, montos);
    }

    private void esperar(NegocioCuotaDto r, int nivel, double mensual, double anual) {
        assertEquals(nivel, r.getNivelOrden());
        assertEquals(mensual, r.getMensual());
        assertEquals(anual, r.getAnual());
    }

    @Test
    void agustinaYJuanrisComidaDiarioGrandeUsuario() {
        NegocioCuotaDto r = c(comida, "USUARIO", true, "GRANDE");
        esperar(r, 2, 35, 420);
        assertTrue(r.isApoyoAplicado());
        // Sin el apoyo (si cobranza lo retira) pagaria el nivel de rentado.
        assertEquals(50d, r.getMensualSinApoyo());
    }

    @Test
    void tacosDePabloComidaDiarioChicoUsuario() {
        esperar(c(comida, "USUARIO", true, "CHICO"), 1, 25, 300);
    }

    @Test
    void localesSantaAnaComidaDiarioChicoRentado() {
        NegocioCuotaDto r = c(comida, "RENTADO", true, "CHICO");
        esperar(r, 2, 35, 420);
        assertFalse(r.isApoyoAplicado()); // rentado: sin apoyo
    }

    @Test
    void bicicletasYFerreteriaBajoUsuario() {
        esperar(c(bajo, "USUARIO", null, null), 0, 0, 0);
        esperar(c(bajo, "RENTADO", null, null), 1, 25, 300);
    }

    @Test
    void carniceriaAltoConsumoSinApoyo() {
        esperar(c(alto, "USUARIO", null, "CHICO"), 4, 100, 1200);
        esperar(c(alto, "USUARIO", null, "GRANDE"), 5, 150, 1800);
        assertFalse(c(alto, "USUARIO", null, "GRANDE").isApoyoAplicado());
    }

    @Test
    void especialNoTieneMontoFijo() {
        NegocioCuotaDto r = c(especial, "USUARIO", null, null);
        assertTrue(r.isNivelEspecial());
        assertNull(r.getMensual());
    }

    @Test
    void sinAguaEsNivelCeroSinServicio() {
        NegocioCuotaDto r = calc.calcular("NO_USA", null, null, null, null, reglas, montos);
        assertTrue(r.isSinServicio());
        esperar(r, 0, 0, 0);
    }

    @Test
    void comidaNoDiarioNoPideTamanoYFaltaInfoSiNoRespondio() {
        NegocioCuotaDto r = c(comida, "USUARIO", false, null);
        assertFalse(r.isPideTamano());
        esperar(r, 1, 25, 300);
        NegocioCuotaDto falta = c(comida, "USUARIO", true, null);
        assertTrue(falta.isFaltaInformacion());
        assertTrue(falta.isPideTamano());
    }
}
