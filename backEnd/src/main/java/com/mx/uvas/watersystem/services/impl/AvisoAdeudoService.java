package com.mx.uvas.watersystem.services.impl;

import com.lowagie.text.DocumentException;
import com.mx.uvas.watersystem.dto.AdeudoLuzUsuarioDto;
import com.mx.uvas.watersystem.dto.AvisoAdeudoAtencionRequestDto;
import com.mx.uvas.watersystem.dto.AvisoAdeudoCambiarFechaPresentacionRequestDto;
import com.mx.uvas.watersystem.dto.AvisoAdeudoCancelarRequestDto;
import com.mx.uvas.watersystem.dto.AvisoAdeudoEntregaRequestDto;
import com.mx.uvas.watersystem.dto.AvisoAdeudoDto;
import com.mx.uvas.watersystem.dto.SiguienteCartaConvenioDto;
import com.mx.uvas.watersystem.dto.AvisoAdeudoGenerarRequestDto;
import com.mx.uvas.watersystem.dto.UsuarioNoRegistradoDto;
import com.mx.uvas.watersystem.dto.UsuarioManualAdeudoDto;
import com.mx.uvas.watersystem.mapping.AvisoAdeudoMapper;
import com.mx.uvas.watersystem.model.AvisoAdeudoEntity;
import com.mx.uvas.watersystem.model.CatalogOptionsEntity;
import com.mx.uvas.watersystem.model.PersonEntity;
import com.mx.uvas.watersystem.model.WaterAgreementEntity;
import com.mx.uvas.watersystem.model.WaterHouseEntity;
import com.mx.uvas.watersystem.model.WaterReceiptEntity;
import com.mx.uvas.watersystem.model.WaterUserChargeEntity;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import com.mx.uvas.watersystem.repositories.IAvisoAdeudoRepository;
import com.mx.uvas.watersystem.repositories.ICatalogOptionsRepository;
import com.mx.uvas.watersystem.repositories.IWaterAgreementRepository;
import com.mx.uvas.watersystem.repositories.IWaterReceiptRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserChargeRepository;
import com.mx.uvas.watersystem.repositories.IWaterUserRepository;
import com.mx.uvas.watersystem.response.AdeudoLuzUsuarioRestResponse;
import com.mx.uvas.watersystem.response.AvisoAdeudoRestResponse;
import com.mx.uvas.watersystem.services.IValorGeneralService;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.CurrentUserService;
import com.mx.uvas.watersystem.utils.ResponseHandler;
import com.mx.uvas.watersystem.utils.ValorGeneralClave;
import com.mx.uvas.watersystem.utils.enums.EstadoCarta;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

// Orquesta el flujo completo de "Cartas de adeudo": lista de candidatos
// (usuarios con adeudo de Luz pendiente, ver AdeudoLuzService), y
// generación del PDF con folio consecutivo asignado + registro histórico
// (ver AvisoAdeudoEntity). No expone nada por sí solo vía REST -- eso lo
// hace AvisoAdeudoController.
@Service
@Slf4j
@AllArgsConstructor
public class AvisoAdeudoService {

    private final AdeudoLuzService adeudoLuzService;
    private final AvisoAdeudoPdfService avisoAdeudoPdfService;
    private final IAvisoAdeudoRepository avisoAdeudoRepository;
    private final IWaterUserRepository waterUserRepository;
    private final IWaterReceiptRepository waterReceiptRepository;
    private final ICatalogOptionsRepository catalogOptionsRepository;
    private final IWaterUserChargeRepository waterUserChargeRepository;
    private final IWaterAgreementRepository waterAgreementRepository;
    private final IValorGeneralService valorGeneralService;
    private final AvisoAdeudoMapper avisoAdeudoMapper;
    private final CurrentUserService currentUserService;

    // Catálogo CONCEPTO_CARGO_EXTRA (pantalla de Catálogos) y el nombre
    // exacto de la opción "Aviso" dentro de él -- ver crearCargoAviso().
    private static final String CATALOGO_CARGO_EXTRA_CLAVE = "CONCEPTO_CARGO_EXTRA";
    private static final String CONCEPTO_AVISO_NOMBRE = "Aviso";
    // Cooperación extraordinaria de mantenimiento de cajón (Art. 10) -- a
    // diferencia del Aviso, no depende de que se genere una carta de un
    // tipo u otro: es $100 por cada uno de estos años que el usuario deba,
    // una sola vez por año (ver crearCargoMantenimiento()). Agregar más
    // años aquí si el Comité decide cobrar otros períodos más adelante.
    // v11 (sept. 2026): "Mantenimiento de cajón" como cargo formal se quitó
    // de este archivo -- ver nota donde estaba crearCargoMantenimiento().
    // El nombre del concepto y los años siguen viviendo en AdeudoLuzService,
    // que es quien ahora calcula este adeudo en vivo.

    // Personas SIN usuario: el Comité cobra Mantenimiento de cajón por estos
    // años ($100 c/u) y el aviso acumula $200 por cada aviso (Primero $200,
    // Segundo $400). Se calcula al generar la carta, sin crear cargos (no
    // tienen cuenta en el sistema). Los años/monto replican los de
    // AdeudoLuzService para usuarios registrados.
    private static final List<Integer> ANIOS_MANTENIMIENTO_NO_REGISTRADO = List.of(2024, 2025);
    private static final double MONTO_MANTENIMIENTO_POR_ANIO = 100d;
    private static final double MONTO_AVISO_RESPALDO = 200d;

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    // NumberFormat no es thread-safe -- se crea una instancia nueva en cada
    // llamada a generar() en vez de un campo estático compartido.

    // Cuota fija anual para personas SIN usuario en el sistema (censo en
    // proceso). A diferencia de AdeudoLuzService, aquí no hay recibos que
    // consultar -- se asume que deben desde que existe el Comité, con la
    // cuota vigente de cada año (dato dado directamente por Ely, no viene
    // de fee_amount). Actualizar este mapa cuando cambie la cuota anual.
    private static final Map<Integer, Double> CUOTAS_FIJAS_NO_REGISTRADO = new TreeMap<>(Map.of(
            2021, 720d,
            2022, 800d,
            2023, 1000d,
            2024, 1100d,
            2025, 1100d,
            2026, 1200d
    ));

    @Transactional(readOnly = true)
    public ResponseEntity<AdeudoLuzUsuarioRestResponse> candidatos() {
        AdeudoLuzUsuarioRestResponse response = new AdeudoLuzUsuarioRestResponse();
        try {
            List<AdeudoLuzUsuarioDto> lista = adeudoLuzService.calcularParaTodos();
            enriquecerConUltimoAviso(lista);
            response.setData(lista);
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Candidatos encontrados");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al calcular los candidatos a carta de adeudo", e);
        }
    }

    // Solo los candidatos de una calle -- para la pantalla, que ahora pide
    // elegir zona y calle primero en vez de calcular el adeudo de TODOS los
    // usuarios activos de una sola vez (lento).
    @Transactional(readOnly = true)
    public ResponseEntity<AdeudoLuzUsuarioRestResponse> candidatosPorCalle(Integer calleId) {
        AdeudoLuzUsuarioRestResponse response = new AdeudoLuzUsuarioRestResponse();
        try {
            long t0 = System.currentTimeMillis();
            List<AdeudoLuzUsuarioDto> lista = adeudoLuzService.calcularParaCalle(calleId);
            long t1 = System.currentTimeMillis();
            enriquecerConUltimoAviso(lista);
            long t2 = System.currentTimeMillis();
            response.setData(lista);
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Candidatos encontrados");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al calcular los candidatos a carta de adeudo", e);
        }
    }

    // Para el botón "Generar Segundo aviso" directo desde una fila del
    // historial (un Primer aviso ya entregado) -- NUNCA se confía en lo
    // que diga esa fila del historial (es solo un snapshot de cuando se
    // generó esa carta); aquí se recalcula todo de cero, igual que antes
    // de generar cartas de verdad, para saber si a estas alturas
    // realmente le toca el Segundo aviso (pudo haber pagado mientras
    // tanto, ya tener un aviso más reciente, o haber entrado en convenio).
    // Regresa una lista de 0 o 1 elemento (mismo contrato que
    // candidatos()/candidatosPorCalle(), para reusar el mismo DTO/response
    // y los mismos campos requiereSegundoAviso/enConvenioVigente que ya
    // entiende el frontend).
    @Transactional(readOnly = true)
    public ResponseEntity<AdeudoLuzUsuarioRestResponse> candidatoUnico(Integer aguaUsuarioId) {
        AdeudoLuzUsuarioRestResponse response = new AdeudoLuzUsuarioRestResponse();
        try {
            List<AdeudoLuzUsuarioDto> lista = adeudoLuzService.calcularParaUsuarios(List.of(aguaUsuarioId));
            enriquecerConUltimoAviso(lista);
            response.setData(lista);
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Estado calculado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al calcular el estado del usuario", e);
        }
    }

    // Control de Primer/Segundo aviso: para cada candidato, busca su aviso
    // ACTIVO más reciente (si tiene) y marca si ya le toca el Segundo aviso
    // (su último aviso fue Primero y ya se entregó, pero sigue debiendo --
    // por eso sigue en la lista de candidatos). Una sola consulta por lote,
    // no una por usuario.
    private void enriquecerConUltimoAviso(List<AdeudoLuzUsuarioDto> lista) {
        if (lista.isEmpty()) {
            return;
        }
        List<Integer> aguaUsuarioIds = lista.stream().map(AdeudoLuzUsuarioDto::getAguaUsuarioId).toList();
        List<AvisoAdeudoEntity> avisos = avisoAdeudoRepository
                .findNoCanceladasDeUsuarios(aguaUsuarioIds);

        Map<Integer, AvisoAdeudoEntity> ultimoPorUsuario = new HashMap<>();
        for (AvisoAdeudoEntity aviso : avisos) {
            // La lista ya viene ordenada por folio (consecutivo global)
            // descendente, así que la primera vez que aparece cada usuario
            // es, precisamente, su aviso más reciente.
            ultimoPorUsuario.putIfAbsent(aviso.getWaterUser().getAguaUsuarioId(), aviso);
        }

        // Convenios activos con fecha comprometida de pago aún no vencida --
        // mientras el usuario esté dentro de ese plazo, se pausa el Segundo
        // aviso (ya vino a hacer un arreglo con el comité, no se le debe
        // empujar el siguiente aviso mientras cumple lo acordado). Si el
        // plazo pasa sin que haya pagado, deja de aparecer aquí (la consulta
        // ya filtra fechaCompromisoPago >= hoy) y vuelve a requerir el
        // Segundo aviso normalmente.
        Map<Integer, WaterAgreementEntity> convenioVigentePorUsuario = new HashMap<>();
        List<WaterAgreementEntity> convenios = waterAgreementRepository
                .findVigentesConCompromisoPorUsuarios(aguaUsuarioIds, LocalDate.now());
        for (WaterAgreementEntity convenio : convenios) {
            // Ya viene ordenado por fecha compromiso ascendente -- si por
            // algún motivo hay más de uno vigente, se queda con el más
            // próximo a vencer.
            convenioVigentePorUsuario.putIfAbsent(convenio.getWaterUser().getAguaUsuarioId(), convenio);
        }

        for (AdeudoLuzUsuarioDto dto : lista) {
            WaterAgreementEntity convenioVigente = convenioVigentePorUsuario.get(dto.getAguaUsuarioId());
            if (convenioVigente != null) {
                dto.setEnConvenioVigente(true);
                dto.setFechaCompromisoConvenio(convenioVigente.getFechaCompromisoPago());
            }

            AvisoAdeudoEntity ultimo = ultimoPorUsuario.get(dto.getAguaUsuarioId());
            if (ultimo == null) {
                continue;
            }
            dto.setUltimoTipoAviso(ultimo.getTipoAviso());
            boolean entregado = ultimo.getFechaEntrega() != null;
            dto.setUltimoAvisoEntregado(entregado);
            dto.setUltimoAvisoFechaEntrega(ultimo.getFechaEntrega());

            // Además del convenio formal (módulo Convenios), el mismo
            // aviso puede traer su propia fecha comprometida cuando se
            // marcó atendida con resultado CONVENIO (ver marcarAtendida()) --
            // no hace falta un convenio formal para pausar el Segundo
            // aviso. Si esa fecha ya venció sin generarse un aviso nuevo,
            // deja de contar aquí y vuelve a requerirse el Segundo
            // normalmente -- justo la regla: incumple -> Segundo aviso;
            // si cumple y en el futuro debe de nuevo, es un aviso nuevo
            // (Primero otra vez), no continúa este mismo.
            boolean convenioPorAviso = "CONVENIO".equalsIgnoreCase(ultimo.getResultadoAtencion())
                    && ultimo.getFechaCompromiso() != null
                    && !ultimo.getFechaCompromiso().isBefore(LocalDate.now());
            if (convenioPorAviso && convenioVigente == null) {
                dto.setEnConvenioVigente(true);
                dto.setFechaCompromisoConvenio(ultimo.getFechaCompromiso());
            }

            dto.setRequiereSegundoAviso(convenioVigente == null && !convenioPorAviso
                    && "PRIMERO".equalsIgnoreCase(ultimo.getTipoAviso()) && entregado);
        }
    }

    // Trae activas Y canceladas -- el frontend las distingue con el campo
    // "cancelada" del DTO y las oculta por default (mismo patrón que ya se
    // usa con los usuarios dados de baja en candidatos), pero permite
    // consultarlas si se filtra explícito por ellas.
    @Transactional(readOnly = true)
    public ResponseEntity<AvisoAdeudoRestResponse> historial() {
        AvisoAdeudoRestResponse response = new AvisoAdeudoRestResponse();
        try {
            List<AvisoAdeudoEntity> avisos = avisoAdeudoRepository.findByEstatusInOrderByFolioNotificacionDesc(List.of(1, 0));
            List<AvisoAdeudoDto> dtos = avisos.stream().map(avisoAdeudoMapper::entityToDto).toList();
            asignarCiclos(dtos);
            response.setData(dtos);
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Historial encontrado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar el historial de avisos", e);
        }
    }

    // Al generar un Segundo aviso, el Primero anterior (mismo usuario, o el
    // folio de origen si es persona sin usuario) queda SUPERADA si todavía
    // no tenía una atención registrada.
    private void marcarPrimerosSuperados(AvisoAdeudoEntity segundo) {
        if (!"SEGUNDO".equalsIgnoreCase(segundo.getTipoAviso())) return;
        List<AvisoAdeudoEntity> primeros = segundo.getWaterUser() != null
                ? avisoAdeudoRepository.findNoCanceladasPorUsuario(segundo.getWaterUser().getAguaUsuarioId())
                : (segundo.getFolioAvisoOrigen() != null
                    ? avisoAdeudoRepository.findByFolioNotificacion(segundo.getFolioAvisoOrigen()) : List.<AvisoAdeudoEntity>of());
        for (AvisoAdeudoEntity p : primeros) {
            if ("PRIMERO".equalsIgnoreCase(p.getTipoAviso()) && !p.estaCancelada()
                    && p.getFolioNotificacion() < segundo.getFolioNotificacion()
                    && p.getFechaAtencion() == null) {
                p.setEstadoCarta(EstadoCarta.SUPERADA);
                avisoAdeudoRepository.save(p);
            }
        }
    }

    // Una persona que no estaba en el sistema ya fue dada de alta (o ya existía):
    // se liga a ese usuario esta carta y todas las demás cartas SIN usuario
    // con el mismo nombre, para que su historial quede junto. No crea cargos.
    @Transactional
    public ResponseEntity<AvisoAdeudoRestResponse> vincularUsuario(Integer avisoAdeudoId, Integer aguaUsuarioId) {
        AvisoAdeudoRestResponse response = new AvisoAdeudoRestResponse();
        try {
            Optional<AvisoAdeudoEntity> avisoOpt = avisoAdeudoRepository.findById(avisoAdeudoId);
            Optional<WaterUserEntity> usuarioOpt = waterUserRepository.findById(aguaUsuarioId);
            if (avisoOpt.isEmpty() || usuarioOpt.isEmpty()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Carta o usuario no encontrado");
                return ResponseEntity.badRequest().body(response);
            }
            AvisoAdeudoEntity aviso = avisoOpt.get();
            if (aviso.getWaterUser() != null) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Esta carta ya tiene un usuario vinculado");
                return ResponseEntity.badRequest().body(response);
            }
            WaterUserEntity usuario = usuarioOpt.get();
            String nombre = normalizarNombre(aviso.getNombreUsuarioTitular());
            List<AvisoAdeudoEntity> aLigar = new java.util.ArrayList<>();
            aLigar.add(aviso);
            for (AvisoAdeudoEntity otro : avisoAdeudoRepository.findAll()) {
                if (otro.getWaterUser() == null && !otro.getAvisoAdeudoId().equals(aviso.getAvisoAdeudoId())
                        && !nombre.isEmpty() && nombre.equals(normalizarNombre(otro.getNombreUsuarioTitular()))) {
                    aLigar.add(otro);
                }
            }
            for (AvisoAdeudoEntity a : aLigar) {
                a.setWaterUser(usuario);
            }
            avisoAdeudoRepository.saveAll(aLigar);

            // Ya con usuario, cada carta (no cancelada) genera su cargo de aviso
            // igual que si se hubiera impreso a nombre del usuario. El cargo se
            // fecha con el día de la carta; si ya existía (mismo folio) no se
            // duplica.
            Integer userIdAdd = currentUserService.getCurrentUserId();
            int cargos = 0;
            double montoCargos = 0d;
            for (AvisoAdeudoEntity a : aLigar) {
                if (a.estaCancelada()) continue;
                LocalDateTime fechaCarta = a.getDateAdd() != null ? a.getDateAdd() : LocalDateTime.now();
                double monto = crearCargoAviso(usuario, a.getTipoAviso(), a.getFolioNotificacion(), userIdAdd, fechaCarta);
                if (monto > 0) {
                    cargos++;
                    montoCargos += monto;
                }
            }

            response.setData(aLigar.stream().map(avisoAdeudoMapper::entityToDto).toList());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE,
                    aLigar.size() + " carta(s) vinculada(s) al usuario " + usuario.getNoUsuario()
                            + "; " + cargos + " cargo(s) de aviso creado(s)"
                            + (cargos > 0 ? " por " + NumberFormat.getCurrencyInstance(new Locale("es", "MX")).format(montoCargos) : ""));
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al vincular la carta con el usuario", e);
        }
    }

    // Corrige el nombre de la carta de una persona SIN usuario en el sistema.
    // Con aplicarATodas, también el de las demás cartas sin usuario que tenían
    // ese mismo nombre. No toca "estatus" ni cartas ligadas a un usuario.
    @Transactional
    public ResponseEntity<AvisoAdeudoRestResponse> cambiarNombre(Integer avisoAdeudoId, String nombreNuevo, boolean aplicarATodas) {
        AvisoAdeudoRestResponse response = new AvisoAdeudoRestResponse();
        try {
            if (nombreNuevo == null || nombreNuevo.isBlank()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Indica el nombre");
                return ResponseEntity.badRequest().body(response);
            }
            Optional<AvisoAdeudoEntity> avisoOpt = avisoAdeudoRepository.findById(avisoAdeudoId);
            if (avisoOpt.isEmpty()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Carta no encontrada");
                return ResponseEntity.badRequest().body(response);
            }
            AvisoAdeudoEntity aviso = avisoOpt.get();
            if (aviso.getWaterUser() != null) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE,
                        "Esta carta ya tiene usuario: el nombre se corrige en la ficha del usuario");
                return ResponseEntity.badRequest().body(response);
            }
            String nuevo = nombreNuevo.trim().replaceAll("\\s+", " ");
            String anterior = normalizarNombre(aviso.getNombreUsuarioTitular());
            List<AvisoAdeudoEntity> aCambiar = new java.util.ArrayList<>();
            aCambiar.add(aviso);
            if (aplicarATodas && !anterior.isEmpty()) {
                for (AvisoAdeudoEntity otro : avisoAdeudoRepository.findAll()) {
                    if (otro.getWaterUser() == null && !otro.getAvisoAdeudoId().equals(aviso.getAvisoAdeudoId())
                            && anterior.equals(normalizarNombre(otro.getNombreUsuarioTitular()))) {
                        aCambiar.add(otro);
                    }
                }
            }
            aCambiar.forEach(a -> a.setNombreUsuarioTitular(nuevo));
            avisoAdeudoRepository.saveAll(aCambiar);

            response.setData(aCambiar.stream().map(avisoAdeudoMapper::entityToDto).toList());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE,
                    "Nombre actualizado en " + aCambiar.size() + " carta(s). Las cartas ya impresas conservan el nombre anterior: reimprímelas si hace falta.");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al cambiar el nombre", e);
        }
    }

    private String normalizarNombre(String nombre) {
        return nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    // Multa acumulada de una persona sin usuario: lo que se lleva en avisos
    // (Primero = 1 x aviso, Segundo = 2 x aviso, con el valor vigente del Aviso).
    private double multaNoRegistrado(String tipoAviso, LocalDateTime ahora) {
        double monto = valorGeneralService.getMontoVigente(ValorGeneralClave.AVISO, ahora.getYear());
        if (monto <= 0) monto = MONTO_AVISO_RESPALDO;
        return monto * ("SEGUNDO".equalsIgnoreCase(tipoAviso) ? 2 : 1);
    }

    private double mantenimientoNoRegistrado() {
        return ANIOS_MANTENIMIENTO_NO_REGISTRADO.size() * MONTO_MANTENIMIENTO_POR_ANIO;
    }

    private String mantenimientoNoRegistradoTexto(NumberFormat formatoMoneda) {
        return ANIOS_MANTENIMIENTO_NO_REGISTRADO.stream()
                .map(a -> formatoMoneda.format(MONTO_MANTENIMIENTO_POR_ANIO) + " - " + a)
                .collect(Collectors.joining(" | "));
    }

    // Segundo aviso de una persona SIN usuario en el sistema, a partir de su
    // Primer aviso ya entregado: mismo nombre/domicilio, multa acumulada de 2
    // avisos y mantenimiento por año, sin crear cargos. Se guarda en el
    // historial ligado al Primero por folioAvisoOrigen.
    @Transactional
    public byte[] generarSegundoNoRegistrado(Integer avisoAdeudoId, LocalDate fechaPresentacion) throws IOException, DocumentException {
        AvisoAdeudoEntity primero = avisoAdeudoRepository.findById(avisoAdeudoId)
                .orElseThrow(() -> new IllegalArgumentException("Aviso no encontrado"));
        if (primero.getWaterUser() != null) {
            throw new IllegalArgumentException("Esta carta es de un usuario registrado: usa el flujo normal de Segundo aviso");
        }
        if (primero.estaCancelada()) {
            throw new IllegalArgumentException("El Primer aviso está cancelado");
        }
        if (!"PRIMERO".equalsIgnoreCase(primero.getTipoAviso()) || primero.getFechaEntrega() == null) {
            throw new IllegalArgumentException("El Primer aviso debe estar entregado");
        }
        boolean yaTiene = avisoAdeudoRepository.findByEstatusInOrderByFolioNotificacionDesc(List.of(1)).stream()
                .filter(a -> !a.estaCancelada())
                .anyMatch(a -> primero.getFolioNotificacion().equals(a.getFolioAvisoOrigen()));
        if (yaTiene) {
            throw new IllegalArgumentException("Este Primer aviso ya tiene Segundo aviso");
        }

        if (fechaPresentacion != null) fechaPresentacion = fechaPresentacion.withDayOfMonth(1);
        NumberFormat formatoMoneda = NumberFormat.getCurrencyInstance(new Locale("es", "MX"));
        LocalDateTime ahora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        Integer folio = Optional.ofNullable(avisoAdeudoRepository.findMaxFolio()).orElse(0) + 1;
        double total = CUOTAS_FIJAS_NO_REGISTRADO.values().stream().mapToDouble(Double::doubleValue).sum();
        String periodos = CUOTAS_FIJAS_NO_REGISTRADO.entrySet().stream()
                .map(e -> e.getKey() + " - " + formatoMoneda.format(e.getValue()))
                .collect(Collectors.joining(" | "));
        double multa = multaNoRegistrado("SEGUNDO", ahora);

        AvisoAdeudoEntity segundoNuevo = avisoAdeudoRepository.save(AvisoAdeudoEntity.builder()
                .folioNotificacion(folio)
                .tipoAviso("SEGUNDO")
                .nombreUsuarioTitular(primero.getNombreUsuarioTitular())
                .domicilioToma(primero.getDomicilioToma())
                .periodosAdeudados(periodos)
                .adeudoTotal(total)
                .multaAcumulada(multa)
                .fechaPresentacion(fechaPresentacion)
                .diaPresentacionPendiente(true)
                .folioAvisoOrigen(primero.getFolioNotificacion())
                .estatus(1)
                .userIdAdd(currentUserService.getCurrentUserId())
                .dateAdd(ahora)
                .build());
        marcarPrimerosSuperados(segundoNuevo);

        CartaAdeudoDatos carta = new CartaAdeudoDatos(
                folio, "SEGUNDO", primero.getNombreUsuarioTitular(), "", primero.getDomicilioToma(),
                total, null, "", periodos + " | Total " + formatoMoneda.format(total),
                fechaPresentacion, true, multa, null, notaDePrimerAviso(primero),
                mantenimientoNoRegistrado(), mantenimientoNoRegistradoTexto(formatoMoneda), null);
        return avisoAdeudoPdfService.generarLote(List.of(carta));
    }

    // Ciclo = Primer aviso (su folio) + los Segundos avisos que le siguen,
    // por usuario. Un Primer aviso nuevo (cuando el usuario vuelve a caer
    // en mora) inicia otro ciclo. Las cartas canceladas no inician ciclo.
    private void asignarCiclos(List<AvisoAdeudoDto> dtos) {
        Map<Integer, List<AvisoAdeudoDto>> porUsuario = new HashMap<>();
        for (AvisoAdeudoDto d : dtos) {
            if (d.getAguaUsuarioId() != null) {
                porUsuario.computeIfAbsent(d.getAguaUsuarioId(), k -> new ArrayList<>()).add(d);
            }
        }
        for (List<AvisoAdeudoDto> lista : porUsuario.values()) {
            lista.sort(java.util.Comparator.comparing(AvisoAdeudoDto::getFolioNotificacion));
            Integer ancla = null;
            int numero = 0;
            for (AvisoAdeudoDto d : lista) {
                boolean cancelada = Boolean.TRUE.equals(d.getCancelada());
                if ("PRIMERO".equalsIgnoreCase(d.getTipoAviso())) {
                    d.setCicloFolio(d.getFolioNotificacion());
                    if (!cancelada) {
                        ancla = d.getFolioNotificacion();
                        numero++;
                        d.setCicloNumero(numero);
                    }
                } else if (ancla != null) {
                    d.setCicloFolio(ancla);
                    d.setCicloNumero(numero);
                } else if (!cancelada) {
                    // Segundo aviso sin Primero (cartas viejas): inicia su propio ciclo.
                    d.setCicloFolio(d.getFolioNotificacion());
                    ancla = d.getFolioNotificacion();
                    numero++;
                    d.setCicloNumero(numero);
                } else {
                    d.setCicloFolio(d.getFolioNotificacion());
                }
            }
            final int total = numero;
            lista.forEach(d -> d.setTotalCiclos(total));
        }
    }

    // Número de ciclo (1, 2, 3...) de una carta dentro de su usuario.
    private Integer cicloNumeroDe(AvisoAdeudoEntity aviso) {
        if (aviso.getWaterUser() == null) return 1;
        Integer cicloFolio = cicloFolioDe(aviso);
        long n = avisoAdeudoRepository
                .findNoCanceladasPorUsuario(aviso.getWaterUser().getAguaUsuarioId())
                .stream()
                .filter(x -> "PRIMERO".equalsIgnoreCase(x.getTipoAviso()) && x.getFolioNotificacion() <= cicloFolio)
                .count();
        return (int) Math.max(n, 1);
    }

    // Folio del ciclo de una carta (ver asignarCiclos()).
    private Integer cicloFolioDe(AvisoAdeudoEntity aviso) {
        if ("PRIMERO".equalsIgnoreCase(aviso.getTipoAviso()) || aviso.getWaterUser() == null) {
            return aviso.getFolioNotificacion();
        }
        return avisoAdeudoRepository
                .findNoCanceladasPorUsuario(aviso.getWaterUser().getAguaUsuarioId())
                .stream()
                .filter(a -> "PRIMERO".equalsIgnoreCase(a.getTipoAviso()) && a.getFolioNotificacion() < aviso.getFolioNotificacion())
                .map(AvisoAdeudoEntity::getFolioNotificacion)
                .findFirst().orElse(aviso.getFolioNotificacion());
    }

    // Convenio al marcar una carta como atendida con resultado CONVENIO: ya
    // NO se crea uno solo (lo que se acordó en cada caso se captura a mano
    // en el convenio, desde el botón de la fila). Aquí solo se mantiene al
    // día un convenio ya ligado, o se liga el que se indicó por folio.
    private void sincronizarConvenio(AvisoAdeudoEntity aviso, Integer userId) {
        if (aviso.getAguaConvenioId() != null) {
            waterAgreementRepository.findById(aviso.getAguaConvenioId()).ifPresent(c -> {
                if (aviso.getFechaCompromiso() != null) {
                    c.setFechaCompromisoPago(aviso.getFechaCompromiso());
                    c.setUserIdUpdate(userId);
                    c.setDateUpdate(LocalDateTime.now());
                    waterAgreementRepository.save(c);
                }
            });
            return;
        }
        if (aviso.getFolioConvenioVinculado() != null) {
            WaterAgreementEntity existente = waterAgreementRepository.findFirstByNoFolio(aviso.getFolioConvenioVinculado());
            if (existente != null) {
                vincularConvenio(aviso, existente, userId);
            }
        }
    }

    // Liga la carta con un convenio formal: la carta queda atendida como
    // CONVENIO (con la fecha comprometida del convenio) y el convenio
    // registra de qué carta/ciclo nació.
    private void vincularConvenio(AvisoAdeudoEntity aviso, WaterAgreementEntity convenio, Integer userId) {
        aviso.setAguaConvenioId(convenio.getAguaConvenioId());
        if (aviso.getFechaAtencion() == null || !"CONVENIO".equals(aviso.getResultadoAtencion())) {
            aviso.setResultadoAtencion("CONVENIO");
            aviso.setFechaAtencion(LocalDateTime.now());
            aviso.setUserIdAtencion(userId);
        }
        if (convenio.getFechaCompromisoPago() != null) {
            aviso.setFechaCompromiso(convenio.getFechaCompromisoPago());
        }
        if (convenio.getOrigen() == null || convenio.getFolioAvisoOrigen() == null) {
            // Un convenio nacido en un recibo conserva su origen RECIBO, pero
            // queda ligado a la carta (folio y ciclo) para el seguimiento.
            if (convenio.getOrigen() == null) convenio.setOrigen("CARTA");
            convenio.setFolioAvisoOrigen(aviso.getFolioNotificacion());
            convenio.setCicloFolio(cicloFolioDe(aviso));
            convenio.setCicloNumero(cicloNumeroDe(aviso));
            waterAgreementRepository.save(convenio);
        }
    }

    // Liga una carta con un convenio YA existente del mismo usuario.
    @Transactional
    public ResponseEntity<AvisoAdeudoRestResponse> ligarConvenio(Integer avisoAdeudoId, Integer aguaConvenioId) {
        AvisoAdeudoRestResponse response = new AvisoAdeudoRestResponse();
        try {
            Optional<AvisoAdeudoEntity> avisoOpt = avisoAdeudoRepository.findById(avisoAdeudoId);
            Optional<WaterAgreementEntity> convenioOpt = waterAgreementRepository.findById(aguaConvenioId);
            if (avisoOpt.isEmpty() || convenioOpt.isEmpty()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Carta o convenio no encontrado");
                return ResponseEntity.badRequest().body(response);
            }
            AvisoAdeudoEntity aviso = avisoOpt.get();
            WaterAgreementEntity convenio = convenioOpt.get();
            if (aviso.estaCancelada()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "La carta está cancelada");
                return ResponseEntity.badRequest().body(response);
            }
            if (aviso.getWaterUser() == null || convenio.getWaterUser() == null
                    || !aviso.getWaterUser().getAguaUsuarioId().equals(convenio.getWaterUser().getAguaUsuarioId())) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "El convenio no corresponde a este usuario");
                return ResponseEntity.badRequest().body(response);
            }
            vincularConvenio(aviso, convenio, currentUserService.getCurrentUserId());
            avisoAdeudoRepository.save(aviso);
            response.setData(List.of(avisoAdeudoMapper.entityToDto(aviso)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Carta ligada al convenio");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al ligar la carta con el convenio", e);
        }
    }

    // Tipo ("PRIMERO"/"SEGUNDO") de la carta activa con ese folio, o null.
    @Transactional(readOnly = true)
    public String tipoAvisoPorFolio(Integer folio) {
        if (folio == null) return null;
        return avisoAdeudoRepository.findByFolioNotificacion(folio).stream()
                .filter(a -> !a.estaCancelada()).map(AvisoAdeudoEntity::getTipoAviso).findFirst().orElse(null);
    }

    // Lo usa WaterReceiptService: el convenio capturado en un recibo se liga a
    // una carta del MISMO usuario (que no esté cancelada). Si no cuadra, no
    // hace nada (el recibo y el convenio ya quedaron guardados).
    @Transactional
    public boolean ligarConvenioDeRecibo(Integer avisoAdeudoId, WaterAgreementEntity convenio) {
        Optional<AvisoAdeudoEntity> opt = avisoAdeudoRepository.findById(avisoAdeudoId);
        if (opt.isEmpty() || convenio == null) return false;
        AvisoAdeudoEntity aviso = opt.get();
        if (aviso.estaCancelada() || aviso.getWaterUser() == null || convenio.getWaterUser() == null
                || !aviso.getWaterUser().getAguaUsuarioId().equals(convenio.getWaterUser().getAguaUsuarioId())) {
            return false;
        }
        vincularConvenio(aviso, convenio, currentUserService.getCurrentUserId());
        avisoAdeudoRepository.save(aviso);
        return true;
    }

    public Double adeudoDeCarta(Integer avisoAdeudoId) {
        return avisoAdeudoRepository.findById(avisoAdeudoId).map(AvisoAdeudoEntity::getAdeudoTotal).orElse(null);
    }

    // Lo usa WaterAgreementService al crear un convenio desde una carta.
    @Transactional
    public void ligarConvenioNuevo(Integer avisoAdeudoId, WaterAgreementEntity convenio) {
        avisoAdeudoRepository.findById(avisoAdeudoId).ifPresent(aviso -> {
            vincularConvenio(aviso, convenio, currentUserService.getCurrentUserId());
            avisoAdeudoRepository.save(aviso);
        });
    }

    // Registra que una carta ya generada fue entregada (o el intento de
    // entrega, si se negaron a recibir o no encontraron a nadie) -- replica
    // los mismos datos que se llenan a mano en la sección "RAZÓN DE
    // NOTIFICACIÓN" de la carta física.
    @Transactional
    public ResponseEntity<AvisoAdeudoRestResponse> marcarEntregada(Integer avisoAdeudoId, AvisoAdeudoEntregaRequestDto request) {
        AvisoAdeudoRestResponse response = new AvisoAdeudoRestResponse();
        try {
            Optional<AvisoAdeudoEntity> avisoOpt = avisoAdeudoRepository.findById(avisoAdeudoId);
            if (avisoOpt.isEmpty()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Aviso no encontrado");
                return ResponseEntity.badRequest().body(response);
            }
            AvisoAdeudoEntity aviso = avisoOpt.get();
            aviso.setFechaEntrega(request.getFechaEntrega() != null ? request.getFechaEntrega() : LocalDateTime.now());
            if (request.getFechaPresentacion() != null) {
                aviso.setFechaPresentacion(request.getFechaPresentacion());
                aviso.setDiaPresentacionPendiente(false);
            }
            // Fecha acordada con el usuario (aparte del día que pide el Comité).
            if (request.getFechaPresentacionAcordada() != null) {
                aviso.setFechaPresentacionAcordada(request.getFechaPresentacionAcordada());
            }
            aviso.setTipoEntrega(request.getTipoEntrega());
            aviso.setNombreReceptor(request.getNombreReceptor());
            aviso.setParentescoReceptor(request.getParentescoReceptor());
            aviso.setNombreNotificador(request.getNombreNotificador());
            aviso.setNombreTestigo1(request.getNombreTestigo1());
            aviso.setNombreTestigo2(request.getNombreTestigo2());
            aviso.setComentarioEntrega(request.getComentarioEntrega());

            // Cuando el motivo es ABONO y se ligó el folio del recibo, ese
            // recibo YA es el soporte del pago -- se valida que exista y,
            // de paso, se cierra la alerta de "pendiente de atención" de
            // una vez (equivale a marcarla atendida con resultado PAGADO),
            // para no obligar a Ely a repetir el mismo folio en un segundo
            // paso.
            Integer folioRecibo = request.getFolioReciboVinculado();
            if (folioRecibo != null) {
                WaterReceiptEntity recibo = waterReceiptRepository.findByNoFolio(folioRecibo);
                if (recibo == null) {
                    response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE,
                            "No se encontró ningún recibo con el folio " + folioRecibo);
                    return ResponseEntity.badRequest().body(response);
                }
                aviso.setFolioReciboVinculado(folioRecibo);
                if ("ABONO".equalsIgnoreCase(request.getTipoEntrega())) {
                    aviso.setResultadoAtencion("PAGADO");
                    aviso.setFechaAtencion(LocalDateTime.now());
                }
            }

            avisoAdeudoRepository.save(aviso);

            response.setData(List.of(avisoAdeudoMapper.entityToDto(aviso)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Entrega registrada");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al registrar la entrega", e);
        }
    }

    // Cancela una carta ya generada (ej. se emitió por error, o el usuario
    // se puso al corriente antes de entregarla) -- se oculta del historial
    // por default pero sigue pudiéndose consultar, no se borra.
    @Transactional
    public ResponseEntity<AvisoAdeudoRestResponse> cancelar(Integer avisoAdeudoId, AvisoAdeudoCancelarRequestDto request) {
        AvisoAdeudoRestResponse response = new AvisoAdeudoRestResponse();
        try {
            Optional<AvisoAdeudoEntity> avisoOpt = avisoAdeudoRepository.findById(avisoAdeudoId);
            if (avisoOpt.isEmpty()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Aviso no encontrado");
                return ResponseEntity.badRequest().body(response);
            }
            AvisoAdeudoEntity aviso = avisoOpt.get();
            // El estatus (borrado lógico) NO se toca: se conserva la trazabilidad.
            aviso.setEstadoCarta(EstadoCarta.CANCELADA);
            aviso.setUserIdCancela(currentUserService.getCurrentUserId());
            aviso.setDateCancela(LocalDateTime.now());
            String comentario = request != null ? request.getComentarioCancela() : null;
            aviso.setComentarioCancela(comentario != null && !comentario.isBlank() ? comentario.trim() : null);
            avisoAdeudoRepository.save(aviso);

            response.setData(List.of(avisoAdeudoMapper.entityToDto(aviso)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Aviso cancelado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al cancelar el aviso", e);
        }
    }

    // Reprograma el día en que el usuario debe presentarse (pedido de Ely,
    // oct. 2026: cartas ya firmadas que no alcanzaron a entregarse a tiempo).
    // No se permite si la carta ya está atendida (pagada/condonada/convenio)
    // o cancelada -- ya no tiene caso. Se conserva la fecha ORIGINAL (solo
    // la primera vez) y el motivo, porque la carta impresa sigue diciendo la
    // fecha con la que se generó.
    @Transactional
    public ResponseEntity<AvisoAdeudoRestResponse> cambiarFechaPresentacion(Integer avisoAdeudoId,
                                                                            AvisoAdeudoCambiarFechaPresentacionRequestDto request) {
        AvisoAdeudoRestResponse response = new AvisoAdeudoRestResponse();
        try {
            if (request == null || request.getFechaPresentacion() == null) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Indica la nueva fecha de presentación");
                return ResponseEntity.badRequest().body(response);
            }
            Optional<AvisoAdeudoEntity> avisoOpt = avisoAdeudoRepository.findById(avisoAdeudoId);
            if (avisoOpt.isEmpty()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Aviso no encontrado");
                return ResponseEntity.badRequest().body(response);
            }
            AvisoAdeudoEntity aviso = avisoOpt.get();
            if (aviso.estaCancelada()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "El aviso está cancelado");
                return ResponseEntity.badRequest().body(response);
            }
            if (aviso.getFechaAtencion() != null) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "El aviso ya fue atendido, no se puede reprogramar");
                return ResponseEntity.badRequest().body(response);
            }
            // Si la carta solo traía el MES (día por definir), esto NO es una
            // reprogramación: es la primera vez que se fija el día. No se
            // marca "Reprogramada" ni se exige motivo.
            if (Boolean.TRUE.equals(aviso.getDiaPresentacionPendiente())) {
                aviso.setFechaPresentacion(request.getFechaPresentacion());
                aviso.setDiaPresentacionPendiente(false);
                avisoAdeudoRepository.save(aviso);
                response.setData(List.of(avisoAdeudoMapper.entityToDto(aviso)));
                response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Día de presentación definido");
                return ResponseEntity.ok(response);
            }
            if (request.getComentario() == null || request.getComentario().isBlank()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Indica el motivo del cambio");
                return ResponseEntity.badRequest().body(response);
            }
            if (aviso.getFechaPresentacionOriginal() == null) {
                aviso.setFechaPresentacionOriginal(aviso.getFechaPresentacion());
            }
            aviso.setFechaPresentacion(request.getFechaPresentacion());
            aviso.setDateCambioFechaPresentacion(LocalDateTime.now());
            aviso.setUserIdCambioFechaPresentacion(currentUserService.getCurrentUserId());
            aviso.setComentarioCambioFechaPresentacion(request.getComentario().trim());
            avisoAdeudoRepository.save(aviso);

            response.setData(List.of(avisoAdeudoMapper.entityToDto(aviso)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Fecha de presentación actualizada");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al cambiar la fecha de presentación", e);
        }
    }

    // Deshace una cancelación hecha por error.
    @Transactional
    public ResponseEntity<AvisoAdeudoRestResponse> reactivar(Integer avisoAdeudoId) {
        AvisoAdeudoRestResponse response = new AvisoAdeudoRestResponse();
        try {
            Optional<AvisoAdeudoEntity> avisoOpt = avisoAdeudoRepository.findById(avisoAdeudoId);
            if (avisoOpt.isEmpty()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Aviso no encontrado");
                return ResponseEntity.badRequest().body(response);
            }
            AvisoAdeudoEntity aviso = avisoOpt.get();
            aviso.setEstadoCarta(null);
            aviso.recalcularEstado();
            aviso.setUserIdCancela(null);
            aviso.setDateCancela(null);
            avisoAdeudoRepository.save(aviso);

            response.setData(List.of(avisoAdeudoMapper.entityToDto(aviso)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Aviso reactivado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al reactivar el aviso", e);
        }
    }

    // Historial completo (activas + canceladas) de un usuario específico --
    // para el acordeón "Cartas generadas" en su ficha (details-user).
    @Transactional(readOnly = true)
    public ResponseEntity<AvisoAdeudoRestResponse> porUsuario(Integer aguaUsuarioId) {
        AvisoAdeudoRestResponse response = new AvisoAdeudoRestResponse();
        try {
            List<AvisoAdeudoEntity> avisos = avisoAdeudoRepository
                    .findByWaterUser_AguaUsuarioIdAndEstatusInOrderByFolioNotificacionDesc(aguaUsuarioId, List.of(1, 0));
            response.setData(avisos.stream().map(avisoAdeudoMapper::entityToDto).toList());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Cartas encontradas");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar las cartas del usuario", e);
        }
    }

    // Cartas ya entregadas a este usuario que aún no se marcan como
    // atendidas -- para la alerta al consultar la ficha del usuario, "a
    // razón de realizar el cobro correspondiente".
    //
    // v11 (sept. 2026, pedido explícito de Ely -- "mientras no sea pagado
    // el recibo no dejes de mostrar el archivo... el convenio es como un
    // estatus pendiente, no que ya no se le dé seguimiento, y si es un
    // Segundo aviso con mayor razón porque son 2 cartas las que se
    // cobran"): antes esta alerta dejaba de mostrarse en cuanto alguien
    // marcaba la carta como "atendida" (fechaAtencion) -- incluyendo el
    // checkbox de la pantalla de captura de recibo, que marca
    // resultadoAtencion='PAGADO' sin checar si el monto capturado de
    // verdad cubre lo que se le cobró en la carta. Ahora la alerta se basa
    // en si el cargo formal "Aviso" de ESA carta (el que se genera en
    // crearCargoAviso(), ligado por su descripción exacta -- "Primer/
    // Segundo aviso de adeudo -- folio N") todavía tiene saldo pendiente,
    // sin importar qué se haya capturado en "marcarAtendida"/convenio. Si
    // por alguna razón no existe ese cargo (ej. cartas viejas de antes de
    // que existiera crearCargoAviso(), o el concepto no estaba en el
    // catálogo al generarla), se usa el criterio anterior (fechaAtencion)
    // como respaldo, para no dejar de alertar sobre esos casos.
    @Transactional(readOnly = true)
    public ResponseEntity<AvisoAdeudoRestResponse> pendientesDeAtencion(Integer aguaUsuarioId) {
        AvisoAdeudoRestResponse response = new AvisoAdeudoRestResponse();
        try {
            List<AvisoAdeudoEntity> entregadas = avisoAdeudoRepository.findEntregadasPorUsuario(aguaUsuarioId);
            List<AvisoAdeudoEntity> pendientes = entregadas.stream()
                    .filter(aviso -> siguePendienteDeCobro(aguaUsuarioId, aviso))
                    .toList();
            response.setData(pendientes.stream().map(avisoAdeudoMapper::entityToDto).toList());
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Pendientes encontrados");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al consultar avisos pendientes de atención", e);
        }
    }

    // Un recibo dejó en $0 el cargo de una carta (línea con "Cargo a liquidar"):
    // la carta pasa a cobrada (PAGADO + folio del recibo). NO toca el convenio
    // ni el adeudo.
    @Transactional
    public void cartaCobradaPorCargo(WaterUserChargeEntity cargo, Integer abonoId, double abonoMonto, Integer folioRecibo) {
        if (cargo == null || cargo.getWaterUser() == null || cargo.getDescripcion() == null) {
            return;
        }
        // El saldo en memoria puede no incluir aún el abono recién guardado.
        boolean incluido = cargo.getPagos() != null && cargo.getPagos().stream()
                .anyMatch(p -> abonoId != null && abonoId.equals(p.getAguaUsuarioCargoPagoId()));
        double saldo = cargo.getSaldo() - (incluido ? 0d : abonoMonto);
        if (saldo > 0.009) {
            return;
        }
        Integer usuarioId = cargo.getWaterUser().getAguaUsuarioId();
        // Se buscan TODAS las cartas no canceladas (no solo findEntregadasPorUsuario):
        // esa consulta oculta los Primeros que ya tienen Segundo posterior, y el cargo
        // de un Primer aviso ya superado también se puede cobrar (caso folio 62/84).
        for (AvisoAdeudoEntity aviso : avisoAdeudoRepository.findNoCanceladasDeUsuarios(List.of(usuarioId))) {
            if (aviso.getFechaEntrega() == null) continue;
            String tipoTexto = "SEGUNDO".equalsIgnoreCase(aviso.getTipoAviso()) ? "Segundo aviso" : "Primer aviso";
            if (!cargo.getDescripcion().equals(tipoTexto + " de adeudo -- folio " + aviso.getFolioNotificacion())) {
                continue;
            }
            if ("PAGADO".equals(aviso.getResultadoAtencion())) {
                return;
            }
            aviso.setResultadoAtencion("PAGADO");
            aviso.setFolioReciboVinculado(folioRecibo);
            if (aviso.getFechaAtencion() == null) {
                aviso.setFechaAtencion(LocalDateTime.now());
            }
            aviso.recalcularEstado();
            avisoAdeudoRepository.save(aviso);
            return;
        }
    }

    private boolean siguePendienteDeCobro(Integer aguaUsuarioId, AvisoAdeudoEntity aviso) {
        String tipoTexto = "SEGUNDO".equalsIgnoreCase(aviso.getTipoAviso()) ? "Segundo aviso" : "Primer aviso";
        String descripcionCargo = tipoTexto + " de adeudo -- folio " + aviso.getFolioNotificacion();
        Optional<WaterUserChargeEntity> cargoOpt = waterUserChargeRepository
                .findFirstByWaterUser_AguaUsuarioIdAndConcepto_NombreAndDescripcionAndEstatus(
                        aguaUsuarioId, CONCEPTO_AVISO_NOMBRE, descripcionCargo, 1);
        if (cargoOpt.isPresent()) {
            return cargoOpt.get().getSaldo() > 0;
        }
        // Sin cargo que checar (caso raro) -- respaldo: el criterio viejo.
        return aviso.getFechaAtencion() == null;
    }

    // Categorías válidas para resultadoAtencion -- igual que tipoAviso/
    // tipoEntrega, es un catálogo chico fijo en código (no tabla), pero a
    // diferencia de esos sí se valida aquí porque alimenta reportes (contar
    // cuántas cartas terminaron pagadas vs condonadas).
    private static final List<String> RESULTADOS_ATENCION_VALIDOS = List.of("PAGADO", "CONDONADO", "CONVENIO", "OTRO");

    // Marca que, tras la entrega, ya se hizo el cobro (o el trámite que
    // corresponda) -- deja de aparecer la alerta al consultar al usuario.
    // Además de la fecha, ahora se captura CÓMO se resolvió (resultadoAtencion,
    // ver RESULTADOS_ATENCION_VALIDOS), un comentario libre opcional, y --
    // opcional también -- el folio del recibo real que corresponde al pago,
    // que se valida contra agua_recibo antes de guardarse como referencia
    // (el monto en sí no se duplica aquí, vive únicamente en el recibo).
    @Transactional
    public ResponseEntity<AvisoAdeudoRestResponse> marcarAtendida(Integer avisoAdeudoId, AvisoAdeudoAtencionRequestDto request) {
        AvisoAdeudoRestResponse response = new AvisoAdeudoRestResponse();
        try {
            Optional<AvisoAdeudoEntity> avisoOpt = avisoAdeudoRepository.findById(avisoAdeudoId);
            if (avisoOpt.isEmpty()) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Aviso no encontrado");
                return ResponseEntity.badRequest().body(response);
            }
            String resultado = request != null ? request.getResultadoAtencion() : null;
            if (resultado == null || resultado.isBlank() || !RESULTADOS_ATENCION_VALIDOS.contains(resultado)) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE,
                        "Indica cómo se resolvió (pagado, condonado, convenio u otro)");
                return ResponseEntity.badRequest().body(response);
            }

            // Un convenio sin fecha comprometida no sirve para pausar el
            // Segundo aviso (no habría con qué compararlo), así que se pide
            // aquí en vez de dejarla como un dato "para después".
            if ("CONVENIO".equals(resultado) && request.getFechaCompromiso() == null) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE,
                        "Indica la fecha en que se comprometió a pagar");
                return ResponseEntity.badRequest().body(response);
            }

            AvisoAdeudoEntity aviso = avisoOpt.get();

            Integer folio = request.getFolioReciboVinculado();
            if (folio != null) {
                WaterReceiptEntity recibo = waterReceiptRepository.findByNoFolio(folio);
                if (recibo == null) {
                    response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE,
                            "No se encontró ningún recibo con el folio " + folio);
                    return ResponseEntity.badRequest().body(response);
                }
                if (aviso.getWaterUser() != null && recibo.getWaterUser() != null
                        && !aviso.getWaterUser().getAguaUsuarioId().equals(recibo.getWaterUser().getAguaUsuarioId())) {
                    response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE,
                            "El recibo con folio " + folio + " no corresponde a este usuario -- revisa el folio");
                    return ResponseEntity.badRequest().body(response);
                }
                aviso.setFolioReciboVinculado(folio);
            } else {
                aviso.setFolioReciboVinculado(null);
            }

            // Folio de convenio -- independiente del recibo, pueden venir
            // ambos a la vez (ver AvisoAdeudoAtencionRequestDto).
            Integer folioConvenio = request.getFolioConvenioVinculado();
            if (folioConvenio != null) {
                WaterAgreementEntity convenio = waterAgreementRepository.findFirstByNoFolio(folioConvenio);
                if (convenio == null) {
                    response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE,
                            "No se encontró ningún convenio con el folio " + folioConvenio);
                    return ResponseEntity.badRequest().body(response);
                }
                if (aviso.getWaterUser() != null && convenio.getWaterUser() != null
                        && !aviso.getWaterUser().getAguaUsuarioId().equals(convenio.getWaterUser().getAguaUsuarioId())) {
                    response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE,
                            "El convenio con folio " + folioConvenio + " no corresponde a este usuario -- revisa el folio");
                    return ResponseEntity.badRequest().body(response);
                }
                aviso.setFolioConvenioVinculado(folioConvenio);
            } else {
                aviso.setFolioConvenioVinculado(null);
            }

            aviso.setResultadoAtencion(resultado);
            aviso.setComentarioAtencion(request.getComentarioAtencion() != null && !request.getComentarioAtencion().isBlank()
                    ? request.getComentarioAtencion().trim() : null);
            // Solo se guarda cuando el resultado es CONVENIO -- si se
            // vuelve a marcar atendida con otro resultado más adelante, se
            // limpia (ya no debe seguir pausando el Segundo aviso).
            aviso.setFechaCompromiso("CONVENIO".equals(resultado) ? request.getFechaCompromiso() : null);
            aviso.setFechaAtencion(LocalDateTime.now());
            aviso.setUserIdAtencion(currentUserService.getCurrentUserId());
            if ("CONVENIO".equals(resultado)) {
                // El seguimiento del convenio vive en el módulo de Convenios.
                sincronizarConvenio(aviso, aviso.getUserIdAtencion());
            }
            // Marcar la carta como cobrada solo cierra el cargo de la carta (su multa):
            // NO toca el convenio ni el adeudo -- el estatus del convenio se
            // cambia aparte, desde Convenios.
            avisoAdeudoRepository.save(aviso);

            response.setData(List.of(avisoAdeudoMapper.entityToDto(aviso)));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Marcado como atendido");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al marcar el aviso como atendido", e);
        }
    }

    // Resultado de generar el lote: el PDF ya armado, cuántas cartas trae
    // realmente, y qué usuarios se omitieron (recalculados justo antes de
    // generar, por si ya no tienen adeudo -- ej. pagaron entre que se armó
    // la lista en pantalla y se dio clic en "Generar").
    public record GenerarAvisosResultado(byte[] pdfBytes, int totalGeneradas, List<Integer> noUsuariosOmitidos) {
    }

    @Transactional
    public GenerarAvisosResultado generar(AvisoAdeudoGenerarRequestDto request) throws IOException, DocumentException {
        String tipoAviso = normalizarTipoAviso(request.getTipoAviso());
        // Solo se pide el MES: se guarda el día 1 y el día real se captura al entregar.
        if (request.getFechaPresentacion() != null) {
            request.setFechaPresentacion(request.getFechaPresentacion().withDayOfMonth(1));
        }
        List<Integer> aguaUsuarioIds = request.getAguaUsuarioIds() != null ? request.getAguaUsuarioIds() : new ArrayList<>();

        // Usuarios manuales marcados con calcularAutomatico=true (pedido de
        // Ely: buscarlos por nombre/número en vez de ubicarlos en la tabla
        // de candidatos filtrada por calle es más rápido, pero el cálculo
        // debe seguir siendo automático) -- se agregan al mismo batch de
        // AdeudoLuzService que los candidatos elegidos por checkbox, para no
        // hacer una llamada aparte por cada uno.
        List<UsuarioManualAdeudoDto> manuales = request.getUsuariosManuales() != null
                ? request.getUsuariosManuales() : new ArrayList<>();
        List<Integer> idsManualAutomatico = manuales.stream()
                .filter(m -> m != null && m.getAguaUsuarioId() != null && Boolean.TRUE.equals(m.getCalcularAutomatico()))
                .map(UsuarioManualAdeudoDto::getAguaUsuarioId)
                .filter(id -> !aguaUsuarioIds.contains(id))
                .distinct()
                .toList();
        List<Integer> idsParaCalculo = new ArrayList<>(aguaUsuarioIds);
        idsParaCalculo.addAll(idsManualAutomatico);

        List<AdeudoLuzUsuarioDto> adeudos = adeudoLuzService.calcularParaUsuarios(idsParaCalculo);
        Map<Integer, AdeudoLuzUsuarioDto> adeudoPorUsuarioId = new HashMap<>();
        for (AdeudoLuzUsuarioDto dto : adeudos) {
            adeudoPorUsuarioId.put(dto.getAguaUsuarioId(), dto);
        }

        List<Integer> omitidos = new ArrayList<>();
        List<CartaAdeudoDatos> cartas = new ArrayList<>();
        List<AvisoAdeudoEntity> paraGuardar = new ArrayList<>();

        // Carta por incumplimiento de convenio (desde Convenios): su texto se
        // imprime en la carta y el convenio queda marcado como Incumplido.
        WaterAgreementEntity convenioIncumplido = request.getAguaConvenioIncumplidoId() != null
                ? waterAgreementRepository.findById(request.getAguaConvenioIncumplidoId()).orElse(null) : null;
        String notaConvenio = notaConvenioIncumplido(convenioIncumplido);

        Integer siguienteFolio = Optional.ofNullable(avisoAdeudoRepository.findMaxFolio()).orElse(0) + 1;
        Integer userIdAdd = currentUserService.getCurrentUserId();
        LocalDateTime ahora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        NumberFormat formatoMoneda = NumberFormat.getCurrencyInstance(new Locale("es", "MX"));

        for (Integer aguaUsuarioId : aguaUsuarioIds) {
            AdeudoLuzUsuarioDto adeudo = adeudoPorUsuarioId.get(aguaUsuarioId);
            if (adeudo == null || adeudo.getAdeudoTotal() == null || adeudo.getAdeudoTotal() <= 0) {
                Optional<WaterUserEntity> u = waterUserRepository.findById(aguaUsuarioId);
                u.ifPresent(waterUserEntity -> omitidos.add(waterUserEntity.getNoUsuario()));
                continue;
            }

            Optional<WaterUserEntity> usuarioOpt = waterUserRepository.findById(aguaUsuarioId);
            if (usuarioOpt.isEmpty()) {
                continue;
            }
            WaterUserEntity usuario = usuarioOpt.get();

            Integer folio = siguienteFolio++;

            String fechaUltimoPagoTexto = adeudo.getFechaUltimoPago() != null
                    ? adeudo.getFechaUltimoPago().format(FORMATO_FECHA)
                    : "";

            // "2023 - $840.00 | 2024 - $1,200.00 | ... | Total $4,340.00" --
            // el desglose por año que ya se calculó (adeudo.periodosAdeudadosTexto)
            // más el total al final, para que el usuario pueda revisar la
            // carta contra su propio cálculo año por año.
            String desglosePorAnio = (adeudo.getPeriodosAdeudadosTexto() != null && !adeudo.getPeriodosAdeudadosTexto().isBlank()
                    ? adeudo.getPeriodosAdeudadosTexto() + " | "
                    : "") + "Total " + formatoMoneda.format(adeudo.getAdeudoTotal());

            // "577 - Juan Pérez" -- número de usuario al frente del nombre,
            // para poder ubicarlo fácil contra el sistema al revisar.
            String nombreConNumero = adeudo.getNoUsuario() + " - " + adeudo.getNombreCompleto();

            // Los cargos automáticos (Aviso, Mantenimiento) se crean ANTES
            // de armar la carta/el snapshot del historial, y su monto se
            // suma aquí a la multa acumulada -- si se crearan después (como
            // pasaba antes), el cargo de ESTE MISMO folio no aparecería en
            // la carta que se está imprimiendo justo ahora, sino hasta la
            // siguiente que se le genere a este usuario.
            double multaAcumulada = adeudo.getMultaAcumulada() != null ? adeudo.getMultaAcumulada() : 0d;

            // Art. 20 del Reglamento: "el primer y el segundo aviso tienen
            // un costo de $200.00 cada uno, cargado a la cuenta del
            // usuario" -- antes había que darlo de alta a mano en
            // Cargos/Multas cada vez; ahora se genera solo al imprimir la
            // carta, para un usuario registrado (no aplica a "no
            // registrados", que no tienen cuenta en el sistema).
            multaAcumulada += crearCargoAviso(usuario, tipoAviso, folio, userIdAdd, ahora);

            // Cooperación extraordinaria de mantenimiento de cajón (Art.
            // 10): $100 por cada año 2024/2025 que este usuario deba.
            //
            // v11 (sept. 2026, pedido explícito de Ely -- "reemplazar todo
            // lo que se haya generado con ese concepto y usar Mtto, para mí
            // es como tenerlo repetido"): ya NO se crea un cargo aparte
            // aquí. AdeudoLuzService.calcularParaCalle()/calcularParaTodos()
            // ya trae mantenimientoPendiente/mantenimientoPorAnio
            // calculados en vivo (checando si el usuario ya dio la
            // cooperación "Mtto" ese año), así que aquí solo se usa tal
            // cual viene -- sin cargo formal de por medio.
            double mantenimientoPendiente = adeudo.getMantenimientoPendiente() != null ? adeudo.getMantenimientoPendiente() : 0d;
            Map<Integer, Double> mantenimientoPorAnio = adeudo.getMantenimientoPorAnio() != null
                    ? adeudo.getMantenimientoPorAnio() : new TreeMap<>();
            // "$100.00 - 2024 | $100.00 - 2025" -- monto antes del año, a
            // diferencia de desglosePorAnio (año antes del monto), por
            // pedido explícito de Ely para este renglón combinado.
            String mantenimientoPorAnioTexto = mantenimientoPorAnio.entrySet().stream()
                    .map(e -> formatoMoneda.format(e.getValue()) + " - " + e.getKey())
                    .collect(Collectors.joining(" | "));

            // Solo para el Segundo aviso: reemplaza las notas genéricas de
            // mantenimiento/Art. 22 Bis por los datos de cuándo y a quién
            // se le entregó el Primer aviso (ver AvisoAdeudoPdfService).
            String notaEntregaPrimerAviso = "SEGUNDO".equalsIgnoreCase(tipoAviso)
                    ? construirNotaEntregaPrimerAviso(aguaUsuarioId)
                    : null;

            cartas.add(new CartaAdeudoDatos(
                    folio,
                    tipoAviso,
                    nombreConNumero,
                    adeudo.getCasaNoTexto(),
                    adeudo.getDomicilioToma(),
                    adeudo.getAdeudoTotal(),
                    adeudo.getNoFolioUltimoPago(),
                    fechaUltimoPagoTexto,
                    desglosePorAnio,
                    request.getFechaPresentacion(),
                    false,
                    multaAcumulada,
                    adeudo.getMultaAcumuladaDesglose(),
                    notaEntregaPrimerAviso,
                    mantenimientoPendiente,
                    mantenimientoPorAnioTexto,
                    null,
                    notaConvenio
            ));

            // El snapshot del historial guarda el nombre SIN el número al
            // frente -- el historial ya arma "noUsuario - nombre" él mismo
            // en pantalla (a partir de waterUser), para no duplicarlo.
            paraGuardar.add(AvisoAdeudoEntity.builder()
                    .folioNotificacion(folio)
                    .tipoAviso(tipoAviso)
                    .nombreUsuarioTitular(adeudo.getNombreCompleto())
                    .noCasa(adeudo.getCasaNo())
                    .noCasaTexto(adeudo.getCasaNoTexto())
                    .domicilioToma(adeudo.getDomicilioToma())
                    .periodosAdeudados(adeudo.getPeriodosAdeudadosTexto())
                    .adeudoTotal(adeudo.getAdeudoTotal())
                    .noFolioUltimoPago(adeudo.getNoFolioUltimoPago())
                    .fechaUltimoPago(adeudo.getFechaUltimoPago())
                    .multaAcumulada(multaAcumulada)
                    .convenioIncumplidoId(convenioIncumplido != null ? convenioIncumplido.getAguaConvenioId() : null)
                    .fechaPresentacion(request.getFechaPresentacion())
                        .diaPresentacionPendiente(true)
                    .estatus(1)
                    .userIdAdd(userIdAdd)
                    .dateAdd(ahora)
                    .waterUser(usuario)
                    .build());
        }

        // Personas SIN usuario en el sistema -- no hay recibos que
        // consultar ni WaterUserEntity al cual ligar, así que se calculan
        // aparte (cuota fija por año). SE GUARDAN en el historial (con
        // usuario vacío y su nombre en nombreUsuarioTitular): antes no se
        // guardaban y su folio se volvía a asignar, duplicándolo (el folio
        // siguiente se toma del mayor folio guardado).
        if (request.getNoRegistrados() != null) {
            for (UsuarioNoRegistradoDto noRegistrado : request.getNoRegistrados()) {
                if (noRegistrado == null || noRegistrado.getNombre() == null || noRegistrado.getNombre().isBlank()) {
                    continue;
                }

                Integer folio = siguienteFolio++;

                double total = CUOTAS_FIJAS_NO_REGISTRADO.values().stream().mapToDouble(Double::doubleValue).sum();
                String desglosePorAnio = CUOTAS_FIJAS_NO_REGISTRADO.entrySet().stream()
                        .map(e -> e.getKey() + " - " + formatoMoneda.format(e.getValue()))
                        .collect(Collectors.joining(" | "))
                        + " | Total " + formatoMoneda.format(total);

                paraGuardar.add(AvisoAdeudoEntity.builder()
                        .folioNotificacion(folio)
                        .tipoAviso(tipoAviso)
                        .nombreUsuarioTitular(noRegistrado.getNombre().trim())
                        .domicilioToma(noRegistrado.getDireccion() != null ? noRegistrado.getDireccion().trim() : "")
                        .periodosAdeudados(CUOTAS_FIJAS_NO_REGISTRADO.entrySet().stream()
                                .map(e -> e.getKey() + " - " + formatoMoneda.format(e.getValue()))
                                .collect(Collectors.joining(" | ")))
                        .adeudoTotal(total)
                        .multaAcumulada(multaNoRegistrado(tipoAviso, ahora))
                        .fechaPresentacion(request.getFechaPresentacion())
                        .diaPresentacionPendiente(true)
                        .estatus(1)
                        .userIdAdd(userIdAdd)
                        .dateAdd(ahora)
                        .build());

                cartas.add(new CartaAdeudoDatos(
                        folio,
                        tipoAviso,
                        noRegistrado.getNombre().trim(),
                        "",
                        noRegistrado.getDireccion() != null ? noRegistrado.getDireccion().trim() : "",
                        total,
                        null,
                        "",
                        desglosePorAnio,
                        request.getFechaPresentacion(),
                        true,
                        multaNoRegistrado(tipoAviso, ahora),
                        null,
                        null,
                        mantenimientoNoRegistrado(),
                        mantenimientoNoRegistradoTexto(formatoMoneda),
                        null
                ));
            }
        }

        // Usuarios YA registrados con monto de adeudo capturado a mano --
        // ver UsuarioManualAdeudoDto. A diferencia de noRegistrados, SÍ
        // tienen aguaUsuarioId real: se les genera el mismo cargo
        // automático de Aviso (Art. 20) que a cualquier otro, y la carta SÍ
        // queda en su historial. El monto de adeudo en sí (Luz/CFE) no se
        // recalcula -- se usa tal cual lo capturado, precisamente porque el
        // cálculo automático no aplica o no lo detecta (motivo que se pide
        // dejar en observacion).
        for (UsuarioManualAdeudoDto manual : manuales) {
            if (manual == null || manual.getAguaUsuarioId() == null) {
                continue;
            }

            // Modo automático: mismo tratamiento que un candidato elegido
            // por checkbox (desglose por año, multa, cargos automáticos de
            // Aviso/Mantenimiento) -- se repite aquí en vez de fusionarlo al
            // bucle principal de arriba, que solo itera aguaUsuarioIds, para
            // no complicar ese flujo ya probado.
            if (Boolean.TRUE.equals(manual.getCalcularAutomatico())) {
                AdeudoLuzUsuarioDto adeudo = adeudoPorUsuarioId.get(manual.getAguaUsuarioId());
                if (adeudo == null || adeudo.getAdeudoTotal() == null || adeudo.getAdeudoTotal() <= 0) {
                    Optional<WaterUserEntity> u = waterUserRepository.findById(manual.getAguaUsuarioId());
                    u.ifPresent(waterUserEntity -> omitidos.add(waterUserEntity.getNoUsuario()));
                    continue;
                }
                Optional<WaterUserEntity> usuarioOpt = waterUserRepository.findById(manual.getAguaUsuarioId());
                if (usuarioOpt.isEmpty()) {
                    continue;
                }
                WaterUserEntity usuario = usuarioOpt.get();

                Integer folio = siguienteFolio++;
                String nombreConNumero = adeudo.getNoUsuario() + " - " + adeudo.getNombreCompleto();
                String fechaUltimoPagoTexto = adeudo.getFechaUltimoPago() != null
                        ? adeudo.getFechaUltimoPago().format(FORMATO_FECHA) : "";
                String desglosePorAnio = (adeudo.getPeriodosAdeudadosTexto() != null && !adeudo.getPeriodosAdeudadosTexto().isBlank()
                        ? adeudo.getPeriodosAdeudadosTexto() + " | " : "") + "Total " + formatoMoneda.format(adeudo.getAdeudoTotal());

                double multaAcumulada = adeudo.getMultaAcumulada() != null ? adeudo.getMultaAcumulada() : 0d;
                multaAcumulada += crearCargoAviso(usuario, tipoAviso, folio, userIdAdd, ahora);

                // v11 (sept. 2026): igual que arriba, ya viene calculado en
                // vivo desde AdeudoLuzService -- sin cargo formal aparte.
                double mantenimientoPendiente = adeudo.getMantenimientoPendiente() != null ? adeudo.getMantenimientoPendiente() : 0d;
                Map<Integer, Double> mantenimientoPorAnio = adeudo.getMantenimientoPorAnio() != null
                        ? adeudo.getMantenimientoPorAnio() : new TreeMap<>();
                String mantenimientoPorAnioTexto = mantenimientoPorAnio.entrySet().stream()
                        .map(e -> formatoMoneda.format(e.getValue()) + " - " + e.getKey())
                        .collect(Collectors.joining(" | "));

                String notaEntregaPrimerAviso = "SEGUNDO".equalsIgnoreCase(tipoAviso)
                        ? construirNotaEntregaPrimerAviso(manual.getAguaUsuarioId())
                        : null;
                String observacionAuto = manual.getObservacion() != null && !manual.getObservacion().isBlank()
                        ? manual.getObservacion().trim() : null;

                cartas.add(new CartaAdeudoDatos(
                        folio,
                        tipoAviso,
                        nombreConNumero,
                        adeudo.getCasaNoTexto(),
                        adeudo.getDomicilioToma(),
                        adeudo.getAdeudoTotal(),
                        adeudo.getNoFolioUltimoPago(),
                        fechaUltimoPagoTexto,
                        desglosePorAnio,
                        request.getFechaPresentacion(),
                        false,
                        multaAcumulada,
                        adeudo.getMultaAcumuladaDesglose(),
                        notaEntregaPrimerAviso,
                        mantenimientoPendiente,
                        mantenimientoPorAnioTexto,
                        observacionAuto
                ));

                paraGuardar.add(AvisoAdeudoEntity.builder()
                        .folioNotificacion(folio)
                        .tipoAviso(tipoAviso)
                        .nombreUsuarioTitular(adeudo.getNombreCompleto())
                        .noCasa(adeudo.getCasaNo())
                        .noCasaTexto(adeudo.getCasaNoTexto())
                        .domicilioToma(adeudo.getDomicilioToma())
                        .periodosAdeudados(adeudo.getPeriodosAdeudadosTexto())
                        .adeudoTotal(adeudo.getAdeudoTotal())
                        .noFolioUltimoPago(adeudo.getNoFolioUltimoPago())
                        .fechaUltimoPago(adeudo.getFechaUltimoPago())
                        .multaAcumulada(multaAcumulada)
                        .fechaPresentacion(request.getFechaPresentacion())
                        .diaPresentacionPendiente(true)
                        .estatus(1)
                        .userIdAdd(userIdAdd)
                        .dateAdd(ahora)
                        .waterUser(usuario)
                        .build());
                continue;
            }

            // Modo 100% manual (comportamiento original): el monto viene
            // capturado a mano, para el caso real donde el cálculo
            // automático no aplica o no lo detecta.
            {
                if (manual.getMontoAdeudo() == null || manual.getMontoAdeudo() <= 0) {
                    continue;
                }

                Optional<WaterUserEntity> usuarioOpt = waterUserRepository.findById(manual.getAguaUsuarioId());
                if (usuarioOpt.isEmpty()) {
                    continue;
                }
                WaterUserEntity usuario = usuarioOpt.get();

                Integer folio = siguienteFolio++;

                String nombreCompleto = buildNombreCompleto(usuario);
                String nombreConNumero = usuario.getNoUsuario() + " - " + nombreCompleto;
                String casaNoTexto = buildCasaNoTexto(usuario);
                String domicilioToma = buildDomicilio(usuario);

                double multaAcumulada = crearCargoAviso(usuario, tipoAviso, folio, userIdAdd, ahora);

                String observacion = manual.getObservacion() != null && !manual.getObservacion().isBlank()
                        ? manual.getObservacion().trim() : null;

                // "Monto capturado manualmente | Total $X" -- mismo criterio
                // visual que el desglose por año normal, pero dejando claro
                // que aquí no hay un cálculo año por año detrás.
                String desglosePorAnio = "Monto capturado manualmente | Total " + formatoMoneda.format(manual.getMontoAdeudo());

                String notaEntregaPrimerAviso = "SEGUNDO".equalsIgnoreCase(tipoAviso)
                        ? construirNotaEntregaPrimerAviso(manual.getAguaUsuarioId())
                        : null;

                cartas.add(new CartaAdeudoDatos(
                        folio,
                        tipoAviso,
                        nombreConNumero,
                        casaNoTexto,
                        domicilioToma,
                        manual.getMontoAdeudo(),
                        null,
                        "",
                        desglosePorAnio,
                        request.getFechaPresentacion(),
                        false,
                        multaAcumulada,
                        null,
                        notaEntregaPrimerAviso,
                        0d,
                        "",
                        observacion
                ));

                paraGuardar.add(AvisoAdeudoEntity.builder()
                        .folioNotificacion(folio)
                        .tipoAviso(tipoAviso)
                        .nombreUsuarioTitular(nombreCompleto)
                        .noCasa(usuario.getWaterHouse() != null ? usuario.getWaterHouse().getCasaNo() : null)
                        .noCasaTexto(casaNoTexto)
                        .domicilioToma(domicilioToma)
                        .periodosAdeudados("Monto capturado manualmente" + (observacion != null ? " -- " + observacion : ""))
                        .adeudoTotal(manual.getMontoAdeudo())
                        .noFolioUltimoPago(null)
                        .fechaUltimoPago(null)
                        .multaAcumulada(multaAcumulada)
                        .fechaPresentacion(request.getFechaPresentacion())
                        .diaPresentacionPendiente(true)
                        .estatus(1)
                        .userIdAdd(userIdAdd)
                        .dateAdd(ahora)
                        .waterUser(usuario)
                        .build());
            }
        }

        if (cartas.isEmpty()) {
            return new GenerarAvisosResultado(new byte[0], 0, omitidos);
        }

        byte[] pdf = avisoAdeudoPdfService.generarLote(cartas);
        avisoAdeudoRepository.saveAll(paraGuardar);
        for (AvisoAdeudoEntity nuevo : paraGuardar) {
            marcarPrimerosSuperados(nuevo);
        }
        if (convenioIncumplido != null && !cartas.isEmpty()) {
            marcarConvenioIncumplido(convenioIncumplido, userIdAdd);
        }

        return new GenerarAvisosResultado(pdf, cartas.size(), omitidos);
    }

    // Reimprime una carta YA generada: mismo folio, sin crear registro nuevo
    // ni cancelar nada. Se arma a partir del snapshot guardado al generarla,
    // con la fecha de presentación vigente (incluye reprogramaciones). El
    // renglón de mantenimiento de cajón no se guarda en el snapshot, por lo
    // que no se reimprime. Devuelve null si no existe o está cancelada.
    @Transactional
    public byte[] reimprimir(Integer avisoAdeudoId, LocalDate nuevoMesPresentacion) throws IOException, DocumentException {
        Optional<AvisoAdeudoEntity> opt = avisoAdeudoRepository.findById(avisoAdeudoId);
        if (opt.isEmpty()) {
            return null;
        }
        AvisoAdeudoEntity a = opt.get();
        if (a.estaCancelada()) {
            return null;
        }
        // Reimprimir una carta que aún no se entrega: puede cambiar el MES de
        // presentación (el día se captura al entregar). Se conserva el mes
        // original (solo la primera vez) para trazabilidad.
        if (nuevoMesPresentacion != null && a.getFechaEntrega() == null
                && Boolean.TRUE.equals(a.getDiaPresentacionPendiente())) {
            LocalDate nuevo = nuevoMesPresentacion.withDayOfMonth(1);
            if (a.getFechaPresentacion() == null || !nuevo.equals(a.getFechaPresentacion())) {
                if (a.getFechaPresentacionOriginal() == null) {
                    a.setFechaPresentacionOriginal(a.getFechaPresentacion());
                }
                a.setFechaPresentacion(nuevo);
                a.setDateCambioFechaPresentacion(LocalDateTime.now());
                a.setUserIdCambioFechaPresentacion(currentUserService.getCurrentUserId());
                a.setComentarioCambioFechaPresentacion("Cambio de mes al reimprimir (carta aún sin entregar)");
                avisoAdeudoRepository.save(a);
            }
        }
        NumberFormat formatoMoneda = NumberFormat.getCurrencyInstance(new Locale("es", "MX"));
        double total = a.getAdeudoTotal() != null ? a.getAdeudoTotal() : 0d;
        String desglose = (a.getPeriodosAdeudados() != null && !a.getPeriodosAdeudados().isBlank()
                ? a.getPeriodosAdeudados() + " | " : "") + "Total " + formatoMoneda.format(total);
        Integer noUsuario = a.getWaterUser() != null ? a.getWaterUser().getNoUsuario() : null;
        String nombre = (noUsuario != null ? noUsuario + " - " : "") + a.getNombreUsuarioTitular();
        boolean sinUsuario = a.getWaterUser() == null;
        String nota = "SEGUNDO".equalsIgnoreCase(a.getTipoAviso())
                ? (sinUsuario ? construirNotaDesdeOrigen(a.getFolioAvisoOrigen())
                              : construirNotaEntregaPrimerAviso(a.getWaterUser().getAguaUsuarioId()))
                : null;
        CartaAdeudoDatos carta = new CartaAdeudoDatos(
                a.getFolioNotificacion(),
                a.getTipoAviso(),
                nombre,
                a.getNoCasaTexto(),
                a.getDomicilioToma(),
                total,
                a.getNoFolioUltimoPago(),
                a.getFechaUltimoPago() != null ? a.getFechaUltimoPago().format(FORMATO_FECHA) : "",
                desglose,
                a.getFechaPresentacion(),
                a.getWaterUser() == null,
                a.getMultaAcumulada() != null && a.getMultaAcumulada() > 0 ? a.getMultaAcumulada()
                        : (sinUsuario ? multaNoRegistrado(a.getTipoAviso(), LocalDateTime.now()) : 0d),
                null,
                nota,
                sinUsuario ? mantenimientoNoRegistrado() : 0d,
                sinUsuario ? mantenimientoNoRegistradoTexto(formatoMoneda) : "",
                null,
                a.getConvenioIncumplidoId() != null
                        ? notaConvenioIncumplido(waterAgreementRepository.findById(a.getConvenioIncumplidoId()).orElse(null)) : null);
        return avisoAdeudoPdfService.generarLote(List.of(carta));
    }

    // Texto de la carta cuando se genera por incumplir un convenio.
    private String notaConvenioIncumplido(WaterAgreementEntity c) {
        if (c == null) return null;
        StringBuilder t = new StringBuilder("El usuario celebró un convenio de pago");
        if (c.getFecha() != null) t.append(" el ").append(c.getFecha().format(FORMATO_FECHA));
        if (c.getNoFolio() != null) t.append(" (folio ").append(c.getNoFolio()).append(")");
        if (c.getFechaCompromisoPago() != null) {
            t.append(", comprometiéndose a pagar a más tardar el ").append(c.getFechaCompromisoPago().format(FORMATO_FECHA));
        }
        t.append(", y NO cumplió con lo acordado; por eso se emite esta carta conforme al procedimiento de cobranza.");
        return t.toString();
    }

    // Deja el convenio con estatus "Incumplido" (opción del catálogo
    // ESTATUS_CONVENIO; si no existe, no se toca nada). No usa "estatus".
    private void marcarConvenioIncumplido(WaterAgreementEntity convenio, Integer userId) {
        marcarConvenioEstatus(convenio, "Incumplido", userId);
    }

    // Cambia el estatus del convenio a la opción del catálogo ESTATUS_CONVENIO
    // con ese nombre (si no existe, no se toca nada). No usa "estatus".
    private void marcarConvenioEstatus(WaterAgreementEntity convenio, String nombreEstatus, Integer userId) {
        catalogOptionsRepository.findByCatalog_ClaveAndNombreAndEstatus("ESTATUS_CONVENIO", nombreEstatus, 1).ifPresent(op -> {
            convenio.setEstatusConvenio(op);
            convenio.setUserIdUpdate(userId);
            convenio.setDateUpdate(LocalDateTime.now());
            waterAgreementRepository.save(convenio);
        });
    }

    // Qué carta procede a partir de un convenio incumplido, según las cartas
    // que ya tiene el usuario: sin cartas o ciclo cerrado por pago ->
    // Primero; Primero entregado -> Segundo; Segundo ya generado -> corte.
    @Transactional(readOnly = true)
    public ResponseEntity<com.mx.uvas.watersystem.utils.RestResponse<SiguienteCartaConvenioDto>> siguienteCartaDeConvenio(Integer aguaConvenioId) {
        var response = new com.mx.uvas.watersystem.utils.RestResponse<SiguienteCartaConvenioDto>();
        try {
            WaterAgreementEntity convenio = waterAgreementRepository.findById(aguaConvenioId).orElse(null);
            if (convenio == null || convenio.getWaterUser() == null) {
                response.addMetadata(Constants.ERROR_RESPONSE_MESSAGE, Constants.ERROR_RESPONSE_CODE, "Convenio no encontrado");
                return ResponseEntity.badRequest().body(response);
            }
            Integer usuarioId = convenio.getWaterUser().getAguaUsuarioId();
            SiguienteCartaConvenioDto r = new SiguienteCartaConvenioDto();
            r.setAguaUsuarioId(usuarioId);
            AvisoAdeudoEntity ultima = avisoAdeudoRepository.findNoCanceladasPorUsuario(usuarioId).stream().findFirst().orElse(null);
            if (ultima == null) {
                r.setTipoAviso("PRIMERO");
                r.setMensaje("El usuario no tiene cartas: procede el Primer aviso.");
            } else {
                r.setFolioBase(ultima.getFolioNotificacion());
                String res = ultima.getResultadoAtencion() == null ? "" : ultima.getResultadoAtencion();
                boolean cerradaPorPago = ultima.getFechaAtencion() != null && (res.equals("PAGADO") || res.equals("CONDONADO"));
                if (cerradaPorPago) {
                    r.setTipoAviso("PRIMERO");
                    r.setMensaje("Su última carta (folio " + ultima.getFolioNotificacion() + ") ya se cerró por pago: procede un nuevo Primer aviso.");
                } else if ("SEGUNDO".equalsIgnoreCase(ultima.getTipoAviso())) {
                    r.setMensaje("Ya tiene Segundo aviso (folio " + ultima.getFolioNotificacion() + "): procede el corte, no otra carta.");
                } else if (ultima.getFechaEntrega() == null) {
                    r.setMensaje("El Primer aviso (folio " + ultima.getFolioNotificacion() + ") todavía no se entrega: regístrale la entrega primero.");
                } else {
                    r.setTipoAviso("SEGUNDO");
                    r.setMensaje("Su Primer aviso (folio " + ultima.getFolioNotificacion() + ") ya se entregó: procede el Segundo aviso.");
                }
            }
            response.setData(List.of(r));
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE, "Calculado");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al calcular la carta del convenio", e);
        }
    }

    // "Calle #número" -- mismo criterio que AdeudoLuzService.buildDomicilio()
    // (duplicado aquí porque ese método es privado y este flujo, a
    // diferencia del normal, no pasa por AdeudoLuzService para nada -- el
    // usuario no salió como candidato, por eso se está capturando a mano).
    private String buildDomicilio(WaterUserEntity user) {
        if (user.getAddress() != null && user.getAddress().getCalle() != null && !user.getAddress().getCalle().isBlank()) {
            String numero = user.getAddress().getNumero();
            return user.getAddress().getCalle() + (numero != null && !numero.isBlank() ? " #" + numero : "");
        }
        WaterHouseEntity casa = user.getWaterHouse();
        if (casa != null) {
            String calle = casa.getCatCalle() != null ? casa.getCatCalle().getNombre() : "";
            String casaNo = casa.getCasaNo() != null ? " #" + casa.getCasaNo() : "";
            return (calle + casaNo).trim();
        }
        return "";
    }

    // "2-D" / "2-I" -- mismo criterio que AdeudoLuzService.buildCasaNoTexto().
    private String buildCasaNoTexto(WaterUserEntity user) {
        WaterHouseEntity casa = user.getWaterHouse();
        if (casa == null || casa.getCasaNo() == null) {
            return "";
        }
        String lado = casa.getLado();
        return lado != null && !lado.isBlank() ? casa.getCasaNo() + "-" + lado : String.valueOf(casa.getCasaNo());
    }

    // Mismo criterio que AdeudoLuzService.buildNombreCompleto().
    private String buildNombreCompleto(WaterUserEntity user) {
        PersonEntity person = user.getPerson();
        if (person == null) return "";
        return String.join(" ",
                        nullToVacio(person.getNombre()), nullToVacio(person.getNombre2()),
                        nullToVacio(person.getApp()), nullToVacio(person.getApm()))
                .replaceAll("\\s+", " ").trim();
    }

    private String nullToVacio(String valor) {
        return valor != null ? valor : "";
    }

    private String normalizarTipoAviso(String valor) {
        if (valor != null && valor.equalsIgnoreCase("SEGUNDO")) {
            return "SEGUNDO";
        }
        return "PRIMERO";
    }

    // Genera automáticamente el cargo de $200 del Art. 20 (costo del
    // Primer/Segundo aviso, "cargado a la cuenta del usuario") -- antes se
    // tenía que capturar a mano en Cargos/Multas cada vez; el monto se toma
    // de Valores Generales (clave AVISO, vigente en el año) en vez de un
    // $200 fijo en código, para que si el Comité lo actualiza ahí, el
    // cargo automático también cambie. Si el concepto "Aviso" no existe en
    // el catálogo CONCEPTO_CARGO_EXTRA (se renombró o se borró desde
    // Catálogos), o si no hay un monto vigente configurado, no se crea el
    // cargo pero tampoco se detiene la generación de la carta -- solo se
    // deja constancia en el log para que se revise. Devuelve el monto
    // agregado (0 si no se creó nada) para que quien llama pueda sumarlo a
    // la "multa acumulada" que se imprime en ESTA MISMA carta -- si no, el
    // cargo recién creado no aparecería sino hasta la siguiente carta que
    // se le genere a este usuario.
    private double crearCargoAviso(WaterUserEntity usuario, String tipoAviso, Integer folio, Integer userIdAdd, LocalDateTime ahora) {
        Optional<CatalogOptionsEntity> conceptoOpt = catalogOptionsRepository
                .findByCatalog_ClaveAndNombreAndEstatus(CATALOGO_CARGO_EXTRA_CLAVE, CONCEPTO_AVISO_NOMBRE, 1);
        if (conceptoOpt.isEmpty()) {
            log.warn("No se encontró el concepto '{}' en el catálogo {} -- no se generó el cargo automático del folio {}",
                    CONCEPTO_AVISO_NOMBRE, CATALOGO_CARGO_EXTRA_CLAVE, folio);
            return 0d;
        }

        String tipoTexto = "SEGUNDO".equalsIgnoreCase(tipoAviso) ? "Segundo aviso" : "Primer aviso";
        // El folio es único por carta (siguienteFolio++), así que se usa
        // como identificador de "ya se generó este cargo" -- a diferencia
        // del nombre del concepto/tipo (que se repite cada vez que a un
        // mismo usuario le toca otro Primer/Segundo aviso, folios
        // distintos, y SÍ debe generar un cargo nuevo cada vez). Evita
        // duplicar el cargo si generar() se llega a invocar dos veces para
        // el mismo folio (doble clic, reintento de red, etc. -- bug
        // reportado por Ely: dos renglones idénticos "folio 38" en
        // agua_usuario_cargo para el mismo usuario).
        String descripcion = tipoTexto + " de adeudo -- folio " + folio;
        boolean yaExiste = waterUserChargeRepository.existsByWaterUser_AguaUsuarioIdAndConcepto_NombreAndDescripcionAndEstatus(
                usuario.getAguaUsuarioId(), CONCEPTO_AVISO_NOMBRE, descripcion, 1);
        if (yaExiste) {
            log.warn("Ya existe un cargo de '{}' con la descripción '{}' para el usuario {} -- no se generó de nuevo (evita duplicado)",
                    CONCEPTO_AVISO_NOMBRE, descripcion, usuario.getNoUsuario());
            return 0d;
        }

        double monto = valorGeneralService.getMontoVigente(ValorGeneralClave.AVISO, ahora.getYear());
        if (monto <= 0) {
            log.warn("El valor vigente de '{}' es $0.00 -- no se generó el cargo automático del folio {}", CONCEPTO_AVISO_NOMBRE, folio);
            return 0d;
        }

        WaterUserChargeEntity cargo = WaterUserChargeEntity.builder()
                .waterUser(usuario)
                .concepto(conceptoOpt.get())
                .descripcion(descripcion)
                .monto(monto)
                .fecha(ahora.toLocalDate())
                .comentario("Generado automáticamente al imprimir la carta (Art. 20 del Reglamento)")
                .estatus(1)
                .userIdAdd(userIdAdd)
                .dateAdd(ahora)
                .build();
        waterUserChargeRepository.save(cargo);
        return monto;
    }

    // v11 (sept. 2026, pedido explícito de Ely): crearCargoMantenimiento()
    // se quitó -- el adeudo de mantenimiento ya no se registra como cargo
    // formal aparte, se calcula en vivo en AdeudoLuzService checando los
    // pagos "Mtto" sueltos (ver comentario ahí). CONCEPTO_MANTENIMIENTO_NOMBRE
    // y ANIOS_MANTENIMIENTO se dejan arriba solo porque AdeudoLuzService
    // sigue usando el nombre del concepto para EXCLUIR cargos viejos de ese
    // tipo (si quedó alguno sin desactivar) de la suma de "multa acumulada".

    // Cuando esta carta es un Segundo aviso, arma un texto con cuándo y a
    // quién se le entregó el Primer aviso más reciente de este mismo
    // usuario (folio, fecha, tipo de entrega) -- para mostrarlo en la
    // carta en vez de las notas genéricas de mantenimiento/Art. 22 Bis
    // (ver agregarPaginaAviso() en AvisoAdeudoPdfService). Null si no hay
    // un Primer aviso entregado que mostrar (no debería pasar en el flujo
    // normal, ya que el Segundo aviso solo se ofrece cuando el Primero ya
    // se entregó -- ver enriquecerConUltimoAviso()).
    private String construirNotaEntregaPrimerAviso(Integer aguaUsuarioId) {
        List<AvisoAdeudoEntity> anteriores = avisoAdeudoRepository
                .findNoCanceladasPorUsuario(aguaUsuarioId);
        AvisoAdeudoEntity primero = anteriores.stream()
                .filter(a -> "PRIMERO".equalsIgnoreCase(a.getTipoAviso()) && a.getFechaEntrega() != null)
                .findFirst()
                .orElse(null);
        if (primero == null) {
            return null;
        }
        return notaDePrimerAviso(primero);
    }

    // Igual que construirNotaEntregaPrimerAviso(), para una persona sin
    // usuario: el Primer aviso se ubica por su folio (folioAvisoOrigen).
    private String construirNotaDesdeOrigen(Integer folioPrimero) {
        if (folioPrimero == null) return null;
        return avisoAdeudoRepository.findByFolioNotificacion(folioPrimero).stream()
                .filter(x -> "PRIMERO".equalsIgnoreCase(x.getTipoAviso()) && x.getFechaEntrega() != null)
                .findFirst().map(this::notaDePrimerAviso).orElse(null);
    }

    private String notaDePrimerAviso(AvisoAdeudoEntity primero) {
        String fechaTexto = primero.getFechaEntrega().toLocalDate().format(FORMATO_FECHA);
        String comoSeEntrego;
        String tipoEntrega = primero.getTipoEntrega();
        if ("TITULAR".equalsIgnoreCase(tipoEntrega)) {
            comoSeEntrego = "al propio titular, quien firmó de recibido";
        } else if ("OTRA_PERSONA".equalsIgnoreCase(tipoEntrega)) {
            String receptor = primero.getNombreReceptor() != null && !primero.getNombreReceptor().isBlank()
                    ? primero.getNombreReceptor() : "otra persona";
            String parentesco = primero.getParentescoReceptor() != null && !primero.getParentescoReceptor().isBlank()
                    ? " (" + primero.getParentescoReceptor() + " del titular)" : "";
            comoSeEntrego = "a " + receptor + parentesco + ", quien firmó de recibido";
        } else if ("SE_NEGO".equalsIgnoreCase(tipoEntrega)) {
            comoSeEntrego = "sin que la persona que atendió aceptara recibir o firmar; se fijó copia en el domicilio, ante testigos";
        } else if ("NO_ENCONTRADO".equalsIgnoreCase(tipoEntrega)) {
            comoSeEntrego = "sin encontrar a persona alguna en el domicilio; se fijó copia, ante testigos";
        } else if ("ABONO".equalsIgnoreCase(tipoEntrega)) {
            comoSeEntrego = "no se dejó, ya que el usuario realizó un abono en el momento";
        } else if ("COMPROMISO".equalsIgnoreCase(tipoEntrega)) {
            comoSeEntrego = "sin que el usuario recibiera el documento; se comprometió a presentarse"
                    + (primero.getFechaPresentacionAcordada() != null
                        ? " el " + primero.getFechaPresentacionAcordada().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) : "");
        } else {
            comoSeEntrego = "conforme consta en el acta de notificación respectiva";
        }

        return "El Primer aviso (folio " + primero.getFolioNotificacion() + ") fue entregado el " + fechaTexto + " " + comoSeEntrego
                + ". Al no haberse puesto al corriente, procede el presente Segundo aviso conforme al Artículo 20 del Reglamento Interno.";
    }
}
