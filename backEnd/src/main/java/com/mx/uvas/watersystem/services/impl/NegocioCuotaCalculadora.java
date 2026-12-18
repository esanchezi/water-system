package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.NegocioCuotaDto;
import com.mx.uvas.watersystem.model.CatalogOptionsEntity;
import com.mx.uvas.watersystem.model.NivelCuotaMontoEntity;
import com.mx.uvas.watersystem.model.ReglaNivelNegocioEntity;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

// Lógica pura del cálculo de cuota de negocio (sin base de datos), para
// poder probarla con los casos reales. Las reglas y los montos llegan de
// las tablas regla_nivel_negocio y nivel_cuota_monto.
@Component
public class NegocioCuotaCalculadora {

    public static final String NO_APLICA = "NO_APLICA";
    public static final String DIARIO = "DIARIO";
    public static final String NO_DIARIO = "NO_DIARIO";
    public static final String RENTADO = "RENTADO";
    public static final String USUARIO = "USUARIO";
    public static final String NO_USA = "NO_USA";

    // El adeudo del titular NO cambia el nivel: el apoyo de un nivel menos se
    // mantiene y retirarlo es una decision de cobranza (por eso se informa el
    // nivel "sin apoyo" como escenario, pero no se aplica).
    public NegocioCuotaDto calcular(String usoAgua, CatalogOptionsEntity grupo, String tipoOcupacion,
                                    Boolean abreDiario, String tamano,
                                    List<ReglaNivelNegocioEntity> reglas, List<NivelCuotaMontoEntity> montos) {
        NegocioCuotaDto r = new NegocioCuotaDto();
        if (NO_USA.equals(usoAgua)) {
            r.setSinServicio(true);
            NivelCuotaMontoEntity cero = montos.stream()
                    .filter(m -> m.getOrden() != null && m.getOrden() == 0).findFirst().orElse(null);
            llenarNivel(r, cero);
            r.setMensual(0d);
            r.setAnual(0d);
            r.setDetalle("Sin servicio: no usa agua del comité");
            return r;
        }
        if (grupo == null || tipoOcupacion == null) {
            r.setFaltaInformacion(true);
            return r;
        }
        r.setGrupoId(grupo.getCatalogoOpcionesId());
        r.setGrupoNombre(grupo.getNombre());

        List<ReglaNivelNegocioEntity> delGrupo = reglas.stream()
                .filter(x -> x.getGrupo() != null && Objects.equals(x.getGrupo().getCatalogoOpcionesId(), grupo.getCatalogoOpcionesId()))
                .toList();
        String frecuencia = abreDiario == null ? null : (abreDiario ? DIARIO : NO_DIARIO);

        r.setPideFrecuencia(delGrupo.stream().anyMatch(x -> !NO_APLICA.equals(x.getFrecuencia())));
        r.setPideTamano(delGrupo.stream()
                .filter(x -> NO_APLICA.equals(x.getFrecuencia()) || frecuencia == null || x.getFrecuencia().equals(frecuencia))
                .anyMatch(x -> !NO_APLICA.equals(x.getTamano())));

        ReglaNivelNegocioEntity regla = delGrupo.stream()
                .filter(x -> NO_APLICA.equals(x.getFrecuencia()) || x.getFrecuencia().equals(frecuencia))
                .filter(x -> NO_APLICA.equals(x.getTamano()) || x.getTamano().equals(tamano))
                .max(Comparator.comparingInt(x -> (NO_APLICA.equals(x.getFrecuencia()) ? 0 : 1)
                        + (NO_APLICA.equals(x.getTamano()) ? 0 : 1)))
                .orElse(null);
        if (regla == null) {
            r.setFaltaInformacion(true);
            return r;
        }

        CatalogOptionsEntity conApoyo = USUARIO.equals(tipoOcupacion) ? regla.getNivelUsuario() : regla.getNivelRentado();
        CatalogOptionsEntity sinApoyo = regla.getNivelRentado();

        r.setNivelConApoyoId(conApoyo.getCatalogoOpcionesId());
        r.setNivelConApoyoNombre(conApoyo.getNombre());
        r.setMensualConApoyo(monto(montos, conApoyo));
        r.setNivelSinApoyoId(sinApoyo.getCatalogoOpcionesId());
        r.setNivelSinApoyoNombre(sinApoyo.getNombre());
        r.setMensualSinApoyo(monto(montos, sinApoyo));

        llenarNivel(r, buscar(montos, conApoyo));
        r.setMensual(r.getMensualConApoyo());
        r.setAnual(r.getMensual() == null ? null : r.getMensual() * 12);
        r.setApoyoAplicado(USUARIO.equals(tipoOcupacion)
                && !Objects.equals(conApoyo.getCatalogoOpcionesId(), sinApoyo.getCatalogoOpcionesId()));
        return r;
    }

    private NivelCuotaMontoEntity buscar(List<NivelCuotaMontoEntity> montos, CatalogOptionsEntity nivel) {
        if (nivel == null) return null;
        return montos.stream()
                .filter(m -> m.getNivel() != null && Objects.equals(m.getNivel().getCatalogoOpcionesId(), nivel.getCatalogoOpcionesId()))
                .max(Comparator.comparing(m -> m.getVigencia() == null ? 0 : m.getVigencia()))
                .orElse(null);
    }

    private Double monto(List<NivelCuotaMontoEntity> montos, CatalogOptionsEntity nivel) {
        NivelCuotaMontoEntity m = buscar(montos, nivel);
        return m == null ? null : m.getMontoMensual();
    }

    private void llenarNivel(NegocioCuotaDto r, NivelCuotaMontoEntity m) {
        if (m == null) return;
        r.setNivelId(m.getNivel().getCatalogoOpcionesId());
        r.setNivelNombre(m.getNivel().getNombre());
        r.setNivelOrden(m.getOrden());
        r.setNivelEspecial(m.getOrden() == null);
    }
}
