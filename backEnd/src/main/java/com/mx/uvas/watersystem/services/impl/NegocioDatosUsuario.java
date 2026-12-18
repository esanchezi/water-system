package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.NegocioBaseUsuarioDto;
import com.mx.uvas.watersystem.dto.NegocioDto;
import com.mx.uvas.watersystem.model.CatalogOptionsEntity;
import com.mx.uvas.watersystem.model.PersonEntity;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;
import java.util.stream.Stream;

// Cuando un local tiene usuario, el USUARIO es la fuente de tres datos:
// el giro, donde se vende (tiene local) y la ocupacion (Es renta = rentado,
// si no, del mismo usuario). Esta clase es el unico lugar que lo interpreta,
// para que el local no guarde ni vuelva a preguntar copias que puedan
// contradecirse.
@Component
public class NegocioDatosUsuario {

    public boolean esNegocio(WaterUserEntity u) {
        return u != null && Boolean.TRUE.equals(u.getEsNegocio());
    }

    public CatalogOptionsEntity giro(WaterUserEntity u) {
        return u == null ? null : u.getGiroNegocio();
    }

    public Boolean tieneLocal(WaterUserEntity u) {
        return u == null ? null : u.getTieneLocal();
    }

    public boolean localEnDomicilio(WaterUserEntity u) {
        return u != null && Boolean.TRUE.equals(u.getLocalEnDomicilio());
    }

    public String ocupacion(WaterUserEntity u) {
        if (u == null) return null;
        return Boolean.TRUE.equals(u.getInmuebleRenta())
                ? NegocioCuotaCalculadora.RENTADO : NegocioCuotaCalculadora.USUARIO;
    }

    // Un usuario solo puede ligarse a un local si ya esta marcado como negocio
    // y tiene giro (eso se captura en su ficha, no en el local), y si no habita
    // domicilio: un local en la calle no se habita. La excepcion es "Local en la
    // casa" (local aparte dentro del domicilio donde el usuario vive).
    public void validarLigable(WaterUserEntity u) {
        if (!esNegocio(u) || giro(u) == null) {
            throw new IllegalArgumentException("El usuario #" + u.getNoUsuario()
                    + " debe estar marcado como negocio y tener giro en su ficha antes de ligarlo a un local");
        }
        if (Boolean.TRUE.equals(u.getHabitaDomicilio()) && !localEnDomicilio(u)) {
            throw new IllegalArgumentException("El usuario #" + u.getNoUsuario()
                    + " tiene marcado \"Habita domicilio\": un local en la calle no se habita. Cambia \"Dónde se vende\" a \"Local en la casa\" o desmárcalo en su ficha");
        }
    }

    // Pone en el dto los datos que vienen del usuario (pisa lo que traiga).
    public void aplicar(NegocioDto dto, WaterUserEntity u) {
        dto.setGiroId(giro(u) == null ? null : giro(u).getCatalogoOpcionesId());
        dto.setTieneLocal(tieneLocal(u));
        dto.setTipoOcupacion(ocupacion(u));
    }

    public NegocioBaseUsuarioDto base(WaterUserEntity u) {
        NegocioBaseUsuarioDto b = new NegocioBaseUsuarioDto();
        b.setAguaUsuarioId(u.getAguaUsuarioId());
        b.setNoUsuario(u.getNoUsuario());
        b.setNombre(nombre(u.getPerson()));
        b.setEsNegocio(esNegocio(u));
        CatalogOptionsEntity g = giro(u);
        b.setGiroId(g == null ? null : g.getCatalogoOpcionesId());
        b.setGiroNombre(g == null ? null : g.getNombre());
        b.setGrupoNombre(g == null || g.getZona() == null ? null : g.getZona().getNombre());
        b.setTieneLocal(tieneLocal(u));
        b.setLocalEnDomicilio(localEnDomicilio(u));
        b.setHabitaDomicilio(Boolean.TRUE.equals(u.getHabitaDomicilio()));
        b.setTipoOcupacion(ocupacion(u));
        return b;
    }

    public String nombre(PersonEntity p) {
        if (p == null) return null;
        return Stream.of(p.getNombre(), p.getNombre2(), p.getApp(), p.getApm())
                .filter(x -> x != null && !x.isBlank()).collect(Collectors.joining(" "));
    }
}
