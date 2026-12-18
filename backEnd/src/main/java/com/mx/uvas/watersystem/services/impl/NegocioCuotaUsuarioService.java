package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.NegocioCuotaDto;
import com.mx.uvas.watersystem.model.*;
import com.mx.uvas.watersystem.repositories.*;
import com.mx.uvas.watersystem.utils.CurrentUserService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;

// Amarra la cuota por nivel del local con la cuota del USUARIO, usando el
// mismo mecanismo que ya existe: cuota (uso + tipo) y cuota_monto por año
// (monto ANUAL por vigencia). Asi el adeudo, los recibos y el cambio de
// cuota de un año a otro funcionan igual que para cualquier usuario.
//
// - Cada nivel tiene su cuota (observaciones "NIVEL_NEGOCIO:<nivel>") con un
//   monto anual (= mensual x 12) por cada vigencia de nivel_cuota_monto.
// - Una cuota especial con monto fijo genera una cuota propia del local.
@Service
@AllArgsConstructor
@Slf4j
public class NegocioCuotaUsuarioService {

    private static final String LLAVE_NIVEL = "NIVEL_NEGOCIO:";
    private static final String LLAVE_ESPECIAL = "ESPECIAL_NEGOCIO:";
    private static final String CATALOGO_TIPO = "TIPO_USUARIO";

    private final IFeeRepository feeRepository;
    private final IFeeAmountRepository feeAmountRepository;
    private final ICatalogOptionsRepository catalogOptionsRepository;
    private final ICatalogRepository catalogRepository;
    private final IWaterUserRepository waterUserRepository;
    private final INivelCuotaMontoRepository nivelRepository;
    private final CurrentUserService currentUserService;

    // Pone al usuario responsable la cuota que le toca al local. Devuelve un
    // texto para mostrar ("Cuota del usuario #433: Nivel 1 ($300 al año)") o
    // null si no hubo cambio.
    @Transactional
    public String asignarAlUsuario(UsuarioNegocioEntity local, NegocioCuotaDto cuota) {
        WaterUserEntity u = local.getWaterUser();
        if (u == null || cuota == null || cuota.isFaltaInformacion()) return null;

        FeeEntity fee;
        String etiqueta;
        if (cuota.isCuotaEspecial() && local.getMontoEspecial() != null) {
            fee = cuotaEspecial(local);
            etiqueta = "Cuota especial";
        } else if (cuota.getNivelNombre() != null && !cuota.isNivelEspecial()) {
            fee = cuotaDeNivel(cuota.getNivelId(), cuota.getNivelNombre());
            etiqueta = "Nivel " + cuota.getNivelNombre();
        } else {
            return null; // nivel Especial sin monto: no se asigna cuota
        }
        if (fee == null) return null;

        FeeEntity anterior = u.getFee();
        boolean cambio = anterior == null || !anterior.getCuotaId().equals(fee.getCuotaId());
        // Solo la cuota: giro, donde se vende y ocupacion son del usuario y no se tocan.
        u.setFee(fee);
        u.setUserIdUpdate(currentUserService.getCurrentUserId());
        u.setDateUpdate(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        waterUserRepository.save(u);

        Double mensual = cuota.getMensual();
        String monto = mensual == null ? "" : " ($" + Math.round(mensual * 12) + " al año)";
        return "Cuota del usuario #" + u.getNoUsuario() + ": " + etiqueta + monto
                + (cambio && anterior != null ? " (antes: " + descripcion(anterior) + ")" : "");
    }

    // Vuelve a calcular los montos anuales de las cuotas de nivel (se llama al
    // cambiar un monto en Cuota de negocios, o al abrir un nuevo año).
    @Transactional
    public void sincronizarNiveles() {
        for (NivelCuotaMontoEntity n : nivelRepository.findByEstatusOrderByVigenciaDescOrdenAsc(1)) {
            if (n.getNivel() == null || n.getOrden() == null || n.getMontoMensual() == null) continue;
            try {
                cuotaDeNivel(n.getNivel().getCatalogoOpcionesId(), n.getNivel().getNombre());
            } catch (Exception e) {
                log.warn("No se pudo sincronizar la cuota del nivel {}", n.getNivel().getNombre(), e);
            }
        }
    }

    // ---------- internos ----------

    private FeeEntity cuotaDeNivel(Integer nivelId, String nivelNombre) {
        if (nivelId == null) return null;
        String llave = LLAVE_NIVEL + nivelNombre;
        FeeEntity fee = feeRepository.findFirstByObservacionesAndEstatus(llave, 1).orElseGet(() -> {
            FeeEntity f = FeeEntity.builder()
                    .observaciones(llave).estatus(1)
                    .uso(catalogOptionsRepository.findFirstByNombreIgnoreCaseAndEstatus("Negocio", 1).orElse(null))
                    .userType(tipoUsuario("Local nivel " + nivelNombre))
                    .userIdAdd(currentUserService.getCurrentUserId())
                    .dateAdd(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                    .feeAmount(new HashSet<>()).build();
            return feeRepository.save(f);
        });
        // Un monto anual por cada vigencia del nivel (mensual x 12).
        for (NivelCuotaMontoEntity n : nivelRepository.findByEstatusOrderByVigenciaDescOrdenAsc(1)) {
            if (n.getNivel() == null || !nivelId.equals(n.getNivel().getCatalogoOpcionesId())) continue;
            if (n.getMontoMensual() == null || n.getVigencia() == null) continue;
            guardarMonto(fee, n.getVigencia(), n.getMontoMensual());
        }
        return fee;
    }

    private FeeEntity cuotaEspecial(UsuarioNegocioEntity local) {
        String llave = LLAVE_ESPECIAL + local.getUsuarioNegocioId();
        FeeEntity fee = feeRepository.findFirstByObservacionesAndEstatus(llave, 1).orElseGet(() -> {
            FeeEntity f = FeeEntity.builder()
                    .observaciones(llave).estatus(1)
                    .uso(catalogOptionsRepository.findFirstByNombreIgnoreCaseAndEstatus("Negocio", 1).orElse(null))
                    .userType(tipoUsuario("Local cuota especial"))
                    .userIdAdd(currentUserService.getCurrentUserId())
                    .dateAdd(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                    .feeAmount(new HashSet<>()).build();
            return feeRepository.save(f);
        });
        // El monto fijo aplica este año y el siguiente; despues se vuelve a
        // acordar (si no hay monto de un año, ese año no genera adeudo).
        int anio = LocalDate.now().getYear();
        guardarMonto(fee, anio, local.getMontoEspecial());
        guardarMonto(fee, anio + 1, local.getMontoEspecial());
        return fee;
    }

    private void guardarMonto(FeeEntity fee, int vigencia, double mensual) {
        int anual = (int) Math.round(mensual * 12);
        FeeAmountEntity m = feeAmountRepository.findByFee_CuotaIdAndVigencia(fee.getCuotaId(), vigencia).orElse(null);
        LocalDateTime ahora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        if (m == null) {
            feeAmountRepository.save(FeeAmountEntity.builder()
                    .fee(fee).cuota(anual).vigencia(vigencia).estatus(1)
                    .observaciones("Cuota por nivel de local").userIdAdd(currentUserService.getCurrentUserId())
                    .dateAdd(ahora).build());
        } else if (m.getCuota() == null || m.getCuota() != anual) {
            m.setCuota(anual);
            m.setUserIdUpdate(currentUserService.getCurrentUserId());
            m.setDateUpdate(ahora);
            feeAmountRepository.save(m);
        }
    }

    // Opcion del catalogo TIPO_USUARIO (se crea si no existe) para que la cuota
    // tenga tipo y se vea en el desplegable como "Local nivel 1 - Negocio ($300)".
    private CatalogOptionsEntity tipoUsuario(String nombre) {
        return catalogOptionsRepository.findByCatalog_ClaveAndNombreAndEstatus(CATALOGO_TIPO, nombre, 1).orElseGet(() -> {
            CatalogEntity cat = catalogRepository.findByClave(CATALOGO_TIPO).orElse(null);
            if (cat == null) return null;
            return catalogOptionsRepository.save(CatalogOptionsEntity.builder()
                    .nombre(nombre).descripcion("Cuota por nivel de local").estatus(1)
                    .userIdAdd(currentUserService.getCurrentUserId())
                    .dateAdd(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
                    .catalog(cat).build());
        });
    }

    private String descripcion(FeeEntity f) {
        String tipo = f.getUserType() != null ? f.getUserType().getNombre() : "";
        String uso = f.getUso() != null ? f.getUso().getNombre() : "";
        return (tipo + " - " + uso).trim();
    }
}
