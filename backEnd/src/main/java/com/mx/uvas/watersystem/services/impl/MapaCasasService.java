package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.AdeudoLuzUsuarioDto;
import com.mx.uvas.watersystem.dto.MapaCasaDto;
import com.mx.uvas.watersystem.model.PreregistroUsuarioEntity;
import com.mx.uvas.watersystem.model.WaterHouseEntity;
import com.mx.uvas.watersystem.repositories.IPreregistroUsuarioRepository;
import com.mx.uvas.watersystem.repositories.IWaterHouseRepository;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import com.mx.uvas.watersystem.repositories.IWaterUserRepository;
import com.mx.uvas.watersystem.response.RestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Slf4j
public class MapaCasasService {

    private final IWaterUserRepository waterUserRepository;
    private final AdeudoLuzService adeudoLuzService;
    private final IWaterHouseRepository houseRepository;
    private final IPreregistroUsuarioRepository preregistroRepository;
    private final com.mx.uvas.watersystem.repositories.IWaterHouseFotoRepository fotoRepository;
    private final com.mx.uvas.watersystem.repositories.IUsuarioNegocioRepository negocioRepository;

    // Todas las casas con coordenadas. Estado: DEBE / CORRIENTE (hay usuario
    // registrado, N usuario != 0) o SIN_USUARIO. Además se listan los
    // pendientes de registro (preregistros pendientes y usuarios propuestos
    // con N usuario 0).
    @Transactional(readOnly = true)
    public ResponseEntity<RestResponse<MapaCasaDto>> listar() {
        RestResponse<MapaCasaDto> r = new RestResponse<>();
        try {
            List<WaterUserEntity> activos = waterUserRepository.findAllActiveWithHouse().stream()
                    .filter(u -> u.getWaterHouse() != null).toList();
            List<WaterUserEntity> registrados = activos.stream()
                    .filter(u -> u.getNoUsuario() != null && u.getNoUsuario() != 0).toList();

            Map<Integer, Double> adeudoPorUsuario = new HashMap<>();
            if (!registrados.isEmpty()) {
                List<Integer> ids = registrados.stream().map(WaterUserEntity::getAguaUsuarioId).toList();
                for (AdeudoLuzUsuarioDto a : adeudoLuzService.calcularParaUsuarios(ids)) {
                    adeudoPorUsuario.put(a.getAguaUsuarioId(), a.getAdeudoTotal() != null ? a.getAdeudoTotal() : 0d);
                }
            }

            Map<Integer, List<WaterUserEntity>> regPorCasa = registrados.stream()
                    .collect(Collectors.groupingBy(u -> u.getWaterHouse().getCasaId()));
            Map<Integer, List<WaterUserEntity>> propPorCasa = activos.stream()
                    .filter(u -> u.getNoUsuario() == null || u.getNoUsuario() == 0)
                    .collect(Collectors.groupingBy(u -> u.getWaterHouse().getCasaId()));
            Map<Integer, List<PreregistroUsuarioEntity>> prePorCasa = preregistroRepository
                    .findByEstatusOrderByFechaRegistroAsc(PreregistroUsuarioEntity.ESTATUS_PENDIENTE).stream()
                    .filter(p -> p.getWaterHouse() != null)
                    .collect(Collectors.groupingBy(p -> p.getWaterHouse().getCasaId()));

            // Foto mas reciente por casa (fecha de la foto, luego id).
            Map<Integer, com.mx.uvas.watersystem.model.WaterHouseFotoEntity> fotoActual = new HashMap<>();
            for (var f : fotoRepository.findByEstatus(1)) {
                Integer cid = f.getWaterHouse().getCasaId();
                var prev = fotoActual.get(cid);
                if (prev == null || fotoMasNueva(f, prev)) fotoActual.put(cid, f);
            }

            // Negocios con cuota por casa (el negocio es un usuario ligado a la casa).
            Map<Integer, Integer> negociosPorCasa = new HashMap<>();
            Map<Integer, Integer> negociosEnCasa = new HashMap<>();
            for (var n : negocioRepository.findByEstatus(1)) {
                if (n.getCasa() != null) {
                    negociosPorCasa.merge(n.getCasa().getCasaId(), 1, Integer::sum);
                    if (n.getLat() == null || n.getLng() == null) {
                        negociosEnCasa.merge(n.getCasa().getCasaId(), 1, Integer::sum);
                    }
                }
            }

            for (WaterHouseEntity h : houseRepository.findAllByOrderByCatCalle_NombreAscLadoAscCasaNoAsc()) {
                if (h.getLat() == null || h.getLng() == null) continue;
                Integer id = h.getCasaId();
                List<WaterUserEntity> lista = regPorCasa.getOrDefault(id, List.of());
                List<WaterUserEntity> prop = propPorCasa.getOrDefault(id, List.of());
                List<PreregistroUsuarioEntity> pre = prePorCasa.getOrDefault(id, List.of());

                MapaCasaDto d = new MapaCasaDto();
                d.setCasaId(id);
                d.setNegocios(negociosPorCasa.getOrDefault(id, 0));
                d.setNegociosEnCasa(negociosEnCasa.getOrDefault(id, 0));
                var fa = fotoActual.get(id);
                if (fa != null) {
                    d.setFotoActualId(fa.getFotoId());
                    d.setFotoActualFecha(fa.getFechaFoto());
                }
                d.setCasaTexto(h.getCasaNo() == null ? "" : h.getCasaNo() + (h.getLado() != null && !h.getLado().isBlank() ? "-" + h.getLado() : ""));
                d.setNombre(h.getNombre());
                d.setCalle(h.getCatCalle() != null ? h.getCatCalle().getNombre() : null);
                d.setCalleId(h.getCatCalle() != null ? h.getCatCalle().getCatalogoOpcionesId() : null);
                d.setLado(h.getLado());
                d.setLat(h.getLat());
                d.setLng(h.getLng());
                double total = 0;
                for (WaterUserEntity u : lista) {
                    MapaCasaDto.Usuario x = new MapaCasaDto.Usuario();
                    x.setAguaUsuarioId(u.getAguaUsuarioId());
                    x.setNoUsuario(u.getNoUsuario());
                    x.setNombre(nombre(u));
                    String est = u.getEstatusComite() != null ? u.getEstatusComite().getNombre() : null;
                    x.setEstatusComite(est);
                    x.setCorte(est != null && est.toLowerCase().contains("corte"));
                    x.setBaja(est != null && est.toLowerCase().contains("baja"));
                    x.setTieneToma(u.getTieneToma());
                    x.setPersonaId(u.getPerson() != null ? u.getPerson().getPersonaId() : null);
                    if (u.getWaterGroup() != null) {
                        x.setGrupoId(u.getWaterGroup().getGrupoId());
                        x.setGrupoNombre(u.getWaterGroup().getNombre());
                    }
                    x.setAdeudoTotal(adeudoPorUsuario.getOrDefault(u.getAguaUsuarioId(), 0d));
                    if (!Boolean.TRUE.equals(x.getBaja())) total += x.getAdeudoTotal();
                    d.getUsuarios().add(x);
                }
                for (WaterUserEntity u : prop) {
                    MapaCasaDto.Pendiente x = new MapaCasaDto.Pendiente();
                    x.setNombre(nombre(u));
                    x.setTipo("PROPUESTO");
                    d.getPendientesRegistro().add(x);
                }
                for (PreregistroUsuarioEntity p : pre) {
                    MapaCasaDto.Pendiente x = new MapaCasaDto.Pendiente();
                    x.setNombre(p.getNombre());
                    x.setTipo("PREREGISTRO");
                    d.getPendientesRegistro().add(x);
                }
                d.setTipo(h.getTipo() != null ? h.getTipo() : "CASA");
                // Los usuarios en baja no cuentan para el color ni los filtros de la casa.
                List<MapaCasaDto.Usuario> vigentes = d.getUsuarios().stream()
                        .filter(x -> !Boolean.TRUE.equals(x.getBaja())).toList();
                d.setSinTomaTotal(Boolean.TRUE.equals(h.getSinToma())
                        || (!vigentes.isEmpty() && vigentes.stream().allMatch(x -> Boolean.FALSE.equals(x.getTieneToma()))));
                d.setSinToma(vigentes.stream().anyMatch(x -> Boolean.FALSE.equals(x.getTieneToma())));
                d.setCorte(vigentes.stream().anyMatch(x -> Boolean.TRUE.equals(x.getCorte())));
                d.setAdeudoTotal(total);
                d.setDebe(total > 0);
                boolean terreno = "TERRENO".equals(h.getTipo()) && vigentes.isEmpty();
                d.setTerreno(terreno);
                d.setEstado(terreno ? "TERRENO" : vigentes.isEmpty() ? "SIN_USUARIO" : (total > 0 ? "DEBE" : "CORRIENTE"));
                r.getData().add(d);
            }
            r.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Casas encontradas");
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            log.error("Error al armar el mapa de casas", e);
            r.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Error al armar el mapa de casas");
            return ResponseEntity.ok(r);
        }
    }

    private boolean fotoMasNueva(com.mx.uvas.watersystem.model.WaterHouseFotoEntity a, com.mx.uvas.watersystem.model.WaterHouseFotoEntity b) {
        java.time.LocalDate fa = a.getFechaFoto() != null ? a.getFechaFoto() : java.time.LocalDate.MIN;
        java.time.LocalDate fb = b.getFechaFoto() != null ? b.getFechaFoto() : java.time.LocalDate.MIN;
        int c = fa.compareTo(fb);
        return c > 0 || (c == 0 && a.getFotoId() > b.getFotoId());
    }

    private String nombre(WaterUserEntity u) {
        if (u.getPerson() == null) return "";
        return java.util.stream.Stream.of(u.getPerson().getNombre(), u.getPerson().getNombre2(), u.getPerson().getApp(), u.getPerson().getApm())
                .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(" "));
    }
}
