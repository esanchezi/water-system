package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.AdeudoLuzUsuarioDto;
import com.mx.uvas.watersystem.dto.CobroSugeridoDto;
import com.mx.uvas.watersystem.dto.CobroSugeridoDto.PartidaCobro;
import com.mx.uvas.watersystem.helpers.WaterHelper;
import com.mx.uvas.watersystem.model.FeeAmountEntity;
import com.mx.uvas.watersystem.model.WaterUserChargeEntity;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import com.mx.uvas.watersystem.repositories.IFeeAmountRepository;
import com.mx.uvas.watersystem.repositories.IWaterReceiptPaymentRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserChargeRepository;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

// Reparte un pago según la prelación del Art. 22 Bis del Reglamento:
//   1) multas / cargos pendientes, de la más vieja a la más nueva;
//   2) cooperación de mantenimiento, año por año;
//   3) aportación de luz (CFE), del año más viejo al más nuevo.
// Si sobra dinero, se aplica como adelanto de la luz del año que entra (y los
// siguientes). El interés moratorio solo se informa: hoy no se guarda como
// cargo, así que no puede liquidarse con un pago.
@Service
@AllArgsConstructor
public class CobroSugeridoService {

    // Mismo concepto que AdeudoLuzService excluye de las multas: el
    // mantenimiento se calcula en vivo por año, no como cargo.
    private static final String CONCEPTO_MANTENIMIENTO_NOMBRE = "Mantenimiento de cajón";
    private static final int MAX_ANIOS_ADELANTO = 3;

    private final WaterHelper waterHelper;
    private final AdeudoLuzService adeudoLuzService;
    private final IWaterUserChargeRepository waterUserChargeRepository;
    private final IFeeAmountRepository feeAmountRepository;
    private final IWaterReceiptPaymentRepository waterReceiptPaymentRepository;

    // Sin monto solo devuelve lo adeudado (para "Poner el total adeudado").
    @Transactional(readOnly = true)
    public CobroSugeridoDto calcular(Integer noUsuario, Double monto) {
        WaterUserEntity user = waterHelper.getWaterUser(noUsuario);

        CobroSugeridoDto dto = new CobroSugeridoDto();
        dto.setNoUsuario(noUsuario);
        dto.setMonto(monto);

        List<PartidaCobro> partidas = new ArrayList<>();
        // Cargos con saldo: los de "Mtto" son la cooperación de mantenimiento (se cobran
        // junto con el mantenimiento calculado, sin duplicarse); el resto son multas.
        List<WaterUserChargeEntity> cargos = cargosPendientes(user);
        agregarMultas(partidas, cargos.stream().filter(c -> !esCargoMantenimiento(c)).toList());
        Map<Integer, WaterUserChargeEntity> cargosMttoPorAnio = cargosMantenimientoPorAnio(cargos);

        List<AdeudoLuzUsuarioDto> adeudo = adeudoLuzService.calcularParaUsuarios(List.of(user.getAguaUsuarioId()));
        if (!adeudo.isEmpty()) {
            AdeudoLuzUsuarioDto a = adeudo.get(0);
            agregarMantenimiento(partidas, a.getMantenimientoPorAnio(), cargosMttoPorAnio);
            agregarPorAnio(partidas, a.getLuzPorAnio(), CobroSugeridoDto.LUZ,
                    "Luz", "Aportación luz", AdeudoLuzService.CONCEPTO_LUZ_ID);
            // Para saber qué meses cubre el pago: cuota anual y lo ya pagado del año.
            // Si el año tiene corte o condonación, la cuota ya no es la anual y no se pueden
            // contar meses: el concepto sale como "A cta".
            java.util.Set<Integer> aniosConAjuste = a.getAniosConAjuste() != null ? a.getAniosConAjuste() : java.util.Set.of();
            partidas.stream().filter(p -> CobroSugeridoDto.LUZ.equals(p.getTipo())).forEach(p -> {
                double cuota = cuotaAnual(user, p.getAnio());
                if (cuota > 0 && !aniosConAjuste.contains(p.getAnio())) {
                    p.setCuotaAnual(cuota);
                    p.setPagadoAntes(r2(Math.max(0d, cuota - p.getPendiente())));
                }
            });
            dto.setInteresMoratorio(a.getInteresMoratorio() != null ? a.getInteresMoratorio() : 0d);
        }

        if (adeudo.isEmpty()) {
            agregarMantenimiento(partidas, null, cargosMttoPorAnio);
        }

        dto.setTotalAdeudado(r2(partidas.stream().mapToDouble(PartidaCobro::getPendiente).sum()));

        double restante = monto != null && monto > 0 ? r2(monto) : 0d;
        for (PartidaCobro p : partidas) {
            double aplica = r2(Math.min(restante, p.getPendiente()));
            p.setAplicado(aplica);
            p.setEstado(aplica <= 0 ? CobroSugeridoDto.PENDIENTE
                    : (aplica >= p.getPendiente() ? CobroSugeridoDto.COMPLETO : CobroSugeridoDto.PARCIAL));
            restante = r2(restante - aplica);
        }

        if (restante > 0) {
            restante = aplicarAdelantoLuz(partidas, user, restante);
        }

        dto.setPartidas(partidas);
        dto.setAplicadoTotal(r2(partidas.stream().mapToDouble(PartidaCobro::getAplicado).sum()));
        dto.setSobrante(restante);
        return dto;
    }

    // Cargos activos con saldo (sin "Mantenimiento de cajón", que se calcula en vivo).
    private List<WaterUserChargeEntity> cargosPendientes(WaterUserEntity user) {
        return waterUserChargeRepository.findByEstatusAndWaterUser_AguaUsuarioIdIn(1, List.of(user.getAguaUsuarioId())).stream()
                .filter(c -> c.getSaldo() > 0)
                .filter(c -> c.getConcepto() == null || !CONCEPTO_MANTENIMIENTO_NOMBRE.equals(c.getConcepto().getNombre()))
                .toList();
    }

    // Los cargos que se capturaron con concepto "Mtto" (ej. "Mtto 2024") son la misma
    // cooperación de mantenimiento que se calcula por año: no son multas.
    private static boolean esCargoMantenimiento(WaterUserChargeEntity c) {
        if (c.getConcepto() == null || c.getConcepto().getNombre() == null) return false;
        String n = c.getConcepto().getNombre().trim();
        return n.equalsIgnoreCase("Mtto") || n.equalsIgnoreCase("Mtto red");
    }

    // Año del cargo de mantenimiento: el de su descripción ("Mtto 2025") o, si no
    // lo trae, el de su fecha.
    private static Integer anioDeCargo(WaterUserChargeEntity c) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(20\\d{2})")
                .matcher(c.getDescripcion() != null ? c.getDescripcion() : "");
        if (m.find()) return Integer.valueOf(m.group(1));
        return c.getFecha() != null ? c.getFecha().getYear() : null;
    }

    private Map<Integer, WaterUserChargeEntity> cargosMantenimientoPorAnio(List<WaterUserChargeEntity> cargos) {
        Map<Integer, WaterUserChargeEntity> porAnio = new TreeMap<>();
        cargos.stream().filter(CobroSugeridoService::esCargoMantenimiento)
                .sorted(Comparator.comparing(WaterUserChargeEntity::getAguaUsuarioCargoId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(c -> {
                    Integer anio = anioDeCargo(c);
                    if (anio != null) porAnio.putIfAbsent(anio, c);
                });
        return porAnio;
    }

    // 1) Multas y demás cargos con saldo, del más viejo al más nuevo.
    private void agregarMultas(List<PartidaCobro> partidas, List<WaterUserChargeEntity> multas) {
        multas.stream()
                .sorted(Comparator
                        .comparing(WaterUserChargeEntity::getFecha, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(WaterUserChargeEntity::getAguaUsuarioCargoId, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(c -> {
                    PartidaCobro p = new PartidaCobro();
                    p.setTipo(CobroSugeridoDto.MULTA);
                    p.setConcepto(c.getConcepto() != null ? c.getConcepto().getNombre() : "Cargo");
                    p.setDescripcion(c.getDescripcion());
                    p.setCargoId(c.getAguaUsuarioCargoId());
                    p.setConceptoId(c.getConcepto() != null ? c.getConcepto().getCatalogoOpcionesId() : null);
                    p.setPendiente(r2(c.getSaldo()));
                    partidas.add(p);
                });
    }

    // 2) Mantenimiento, año por año. Si el año tiene un cargo "Mtto" se usa ese (así el
    // pago lo abona) y no se repite el calculado; los demás años salen del cálculo en vivo.
    private void agregarMantenimiento(List<PartidaCobro> partidas, Map<Integer, Double> calculado,
                                      Map<Integer, WaterUserChargeEntity> cargosPorAnio) {
        Map<Integer, Double> montos = new TreeMap<>();
        if (calculado != null) calculado.forEach((anio, monto) -> { if (monto != null && monto > 0) montos.put(anio, monto); });
        cargosPorAnio.forEach((anio, c) -> montos.put(anio, c.getSaldo()));

        montos.forEach((anio, monto) -> {
            PartidaCobro p = new PartidaCobro();
            p.setTipo(CobroSugeridoDto.MANTENIMIENTO);
            p.setConcepto("Mantenimiento");
            p.setDescripcion("Mtto red " + anio);
            p.setAnio(anio);
            p.setConceptoId(AdeudoLuzService.CONCEPTO_MTTO_ID);
            WaterUserChargeEntity cargo = cargosPorAnio.get(anio);
            if (cargo != null) p.setCargoId(cargo.getAguaUsuarioCargoId());
            p.setPendiente(r2(monto));
            partidas.add(p);
        });
    }

    // 2) y 3) Mantenimiento y luz: una partida por año, del más viejo al más nuevo.
    private void agregarPorAnio(List<PartidaCobro> partidas, Map<Integer, Double> montos, String tipo,
                                String concepto, String descripcion, Integer conceptoId) {
        if (montos == null) return;
        new TreeMap<>(montos).forEach((anio, monto) -> {
            if (monto == null || monto <= 0) return;
            PartidaCobro p = new PartidaCobro();
            p.setTipo(tipo);
            p.setConcepto(concepto);
            p.setDescripcion(descripcion + " " + anio);
            p.setAnio(anio);
            p.setConceptoId(conceptoId);
            p.setPendiente(r2(monto));
            partidas.add(p);
        });
    }

    // Lo que sobra se aplica como adelanto de la luz del año que entra y, si
    // aún sobra, de los siguientes. Cada año se topa en lo que le falta de su
    // cuota anual; si esa cuota todavía no está dada de alta (apertura de año),
    // se aplica todo lo restante a ese año. Regresa lo que no se pudo aplicar.
    private double aplicarAdelantoLuz(List<PartidaCobro> partidas, WaterUserEntity user, double restante) {
        int anio = LocalDate.now().getYear() + 1;
        for (int i = 0; i < MAX_ANIOS_ADELANTO && restante > 0; i++, anio++) {
            double cuota = cuotaAnual(user, anio);
            double pagado = luzPagada(user, anio);
            double falta = cuota > 0 ? r2(Math.max(0d, cuota - pagado)) : -1d;
            if (cuota > 0 && falta <= 0) continue;

            double aplica = falta < 0 ? restante : r2(Math.min(restante, falta));
            PartidaCobro p = new PartidaCobro();
            p.setTipo(CobroSugeridoDto.LUZ_ADELANTO);
            p.setConcepto("Luz");
            p.setDescripcion("Adelanto luz " + anio);
            p.setAnio(anio);
            p.setConceptoId(AdeudoLuzService.CONCEPTO_LUZ_ID);
            p.setPendiente(falta < 0 ? aplica : falta);
            if (cuota > 0) {
                p.setCuotaAnual(cuota);
                p.setPagadoAntes(r2(pagado));
            }
            p.setAplicado(aplica);
            // Sin la cuota del año dada de alta no se puede saber si el año
            // queda completo: se trata como abono (no tilda el año ni dice Ene-Dic).
            p.setEstado(falta >= 0 && aplica >= falta ? CobroSugeridoDto.COMPLETO : CobroSugeridoDto.PARCIAL);
            partidas.add(p);
            restante = r2(restante - aplica);
            if (falta < 0) break;
        }
        return restante;
    }

    private double cuotaAnual(WaterUserEntity user, int anio) {
        if (user.getFee() == null) return 0d;
        Integer cuotaId = user.getFee().getCuotaId();
        return feeAmountRepository.findByVigencia(anio).stream()
                .filter(fa -> fa.getFee() != null && cuotaId.equals(fa.getFee().getCuotaId()))
                .map(FeeAmountEntity::getCuota)
                .filter(c -> c != null)
                .mapToDouble(Number::doubleValue)
                .findFirst().orElse(0d);
    }

    private double luzPagada(WaterUserEntity user, int anio) {
        return waterReceiptPaymentRepository.findByConceptoAndAnio(AdeudoLuzService.CONCEPTO_LUZ_ID, anio).stream()
                .filter(p -> p.getWaterReceipt() != null && p.getWaterReceipt().getWaterUser() != null
                        && user.getAguaUsuarioId().equals(p.getWaterReceipt().getWaterUser().getAguaUsuarioId()))
                .mapToDouble(p -> p.getMontoAplicado() != null ? p.getMontoAplicado() : 0d)
                .sum();
    }

    private static double r2(double v) {
        return Math.round(v * 100d) / 100d;
    }
}
