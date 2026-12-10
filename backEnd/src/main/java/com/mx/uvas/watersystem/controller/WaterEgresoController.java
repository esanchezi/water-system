package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.WaterEgresoDto;
import com.mx.uvas.watersystem.dto.WaterEgresoEmitirDto;
import com.mx.uvas.watersystem.dto.WaterEgresoFusionarDto;
import com.mx.uvas.watersystem.dto.WaterEgresoGastoDto;
import com.mx.uvas.watersystem.dto.WaterEgresoMarcarDto;
import com.mx.uvas.watersystem.response.WaterEgresoGastoRestResponse;
import com.mx.uvas.watersystem.response.WaterEgresoRestResponse;
import com.mx.uvas.watersystem.services.IWaterEgresoService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/v1/waterEgreso")
@AllArgsConstructor
public class WaterEgresoController {

    private final IWaterEgresoService waterEgresoService;
    private final com.mx.uvas.watersystem.services.impl.WaterEgresoListaService egresoListaService;
    private final com.mx.uvas.watersystem.services.impl.WaterEgresoUsuarioService egresoUsuarioService;

    @GetMapping("/")
    public ResponseEntity<WaterEgresoRestResponse> getAll() {
        return waterEgresoService.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<WaterEgresoRestResponse> getById(@PathVariable Integer id) {
        return waterEgresoService.findById(id);
    }

    @PostMapping("/")
    public ResponseEntity<WaterEgresoRestResponse> create(@RequestBody WaterEgresoDto request) {
        return waterEgresoService.create(request);
    }

    @PutMapping("/{id}/deactivate")
    public ResponseEntity<WaterEgresoRestResponse> deactivate(@PathVariable Integer id) {
        return waterEgresoService.deactivate(id);
    }

    // Actualiza (parcial) revisado/validadoFisico de un vale, para la limpieza histórica.
    @PutMapping("/{id}/marcar")
    public ResponseEntity<WaterEgresoRestResponse> marcar(@PathVariable Integer id, @RequestBody WaterEgresoMarcarDto request) {
        return waterEgresoService.marcar(id, request);
    }

    // Captura de un gasto suelto durante el mes (todavía sin vale).
    @PostMapping("/gasto")
    public ResponseEntity<WaterEgresoGastoRestResponse> crearGasto(@RequestBody WaterEgresoGastoDto request) {
        return waterEgresoService.crearGasto(request);
    }

    // Edita un vale ya emitido.
    @PutMapping("/{id}")
    public ResponseEntity<WaterEgresoRestResponse> actualizarVale(@PathVariable Integer id, @RequestBody WaterEgresoDto request) {
        return waterEgresoService.actualizarVale(id, request);
    }

    // Quita (desactiva) un gasto, pendiente o dentro de un vale.
    @PutMapping("/gasto/{id}/deactivate")
    public ResponseEntity<WaterEgresoGastoRestResponse> desactivarGasto(@PathVariable Integer id) {
        return waterEgresoService.desactivarGasto(id);
    }

    // Agrega un gasto directamente a un vale ya emitido.
    @PostMapping("/{valeId}/gasto")
    public ResponseEntity<WaterEgresoGastoRestResponse> crearGastoEnVale(@PathVariable Integer valeId, @RequestBody WaterEgresoGastoDto request) {
        return waterEgresoService.crearGastoEnVale(valeId, request);
    }

    // Corrige un gasto que sigue pendiente (aún no incluido en un vale).
    @PutMapping("/gasto/{id}")
    public ResponseEntity<WaterEgresoGastoRestResponse> actualizarGasto(@PathVariable Integer id, @RequestBody WaterEgresoGastoDto request) {
        return waterEgresoService.actualizarGasto(id, request);
    }

    // Lista plana de todos los gastos (lineas de vales, pendientes y vales directos).
    @GetMapping("/gastos")
    public ResponseEntity<com.mx.uvas.watersystem.response.WaterEgresoGastoListaRestResponse> todosLosGastos() {
        return egresoListaService.todos();
    }

    // Gastos ligados a usuarios (reporte de cortes y ficha del usuario).
    @GetMapping("/relacionados")
    public ResponseEntity<com.mx.uvas.watersystem.response.WaterEgresoRelacionadoRestResponse> relacionados(
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate desde,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate hasta,
            @RequestParam(required = false) String motivo,
            @RequestParam(required = false) Integer aguaUsuarioId) {
        return egresoUsuarioService.relacionados(desde, hasta, motivo, aguaUsuarioId);
    }

    // Gastos sueltos capturados en el mes, pendientes de incluirse en un vale.
    @GetMapping("/pendientes")
    public ResponseEntity<WaterEgresoGastoRestResponse> getPendientes() {
        return waterEgresoService.findPendientes();
    }

    // Junta los gastos pendientes seleccionados en un solo vale de fin de mes.
    @PostMapping("/emitir")
    public ResponseEntity<WaterEgresoRestResponse> emitirVale(@RequestBody WaterEgresoEmitirDto request) {
        return waterEgresoService.emitirVale(request);
    }

    // Fusiona varios vales ya emitidos en uno nuevo más grande.
    @PostMapping("/fusionar")
    public ResponseEntity<WaterEgresoRestResponse> fusionarVales(@RequestBody WaterEgresoFusionarDto request) {
        return waterEgresoService.fusionarVales(request);
    }

}
