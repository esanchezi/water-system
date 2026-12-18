package com.mx.uvas.watersystem.controller;


import com.mx.uvas.watersystem.dto.WaterReceiptDto;
import com.mx.uvas.watersystem.response.WaterReceiptRestResponse;
import com.mx.uvas.watersystem.services.IWaterReceiptService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/v1/waterReceipt" )
@AllArgsConstructor
public class WaterReceiptController {

    private final IWaterReceiptService waterReceiptService;

    @GetMapping("/")
    public ResponseEntity<WaterReceiptRestResponse> findAllByEstatus() {
        return waterReceiptService.findAllByEstatus();
    }

    // Fechas en formato yyyy-MM-dd, ambas opcionales (sin ellas = todo el
    // historial).
    @GetMapping("/filtrar")
    public ResponseEntity<WaterReceiptRestResponse> findByRangoFechas(
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate desde,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate hasta) {
        return waterReceiptService.findByRangoFechas(desde, hasta);
    }

    @GetMapping("/findByNoFolioOrNoUsuario/{no}")
    public ResponseEntity<WaterReceiptRestResponse> findByNoFolioOrNoUsuario(@PathVariable Integer no) {
        return waterReceiptService.findByNoFolioOrNoUsuario(no);
    }

    @GetMapping("/findByNoUsuario/{noUser}")
    public ResponseEntity<WaterReceiptRestResponse> findByNoUsuario(@PathVariable Integer noUser) {
        return waterReceiptService.findByNoUsuario(noUser);
    }

    @GetMapping("/porFolio/{folio}")
    public ResponseEntity<WaterReceiptRestResponse> findByNoFolioExacto(@PathVariable Integer folio) {
        return waterReceiptService.findByNoFolioExacto(folio);
    }

    // Siguiente folio consecutivo para un recibo nuevo: { "siguienteFolio": 1234 }.
    @GetMapping("/siguienteFolio")
    public ResponseEntity<java.util.Map<String, Integer>> siguienteFolio() {
        return ResponseEntity.ok(java.util.Map.of("siguienteFolio", waterReceiptService.siguienteFolio()));
    }

    @PostMapping("/")
    public ResponseEntity<WaterReceiptDto> post (@RequestBody WaterReceiptDto request){
        return ResponseEntity.ok(waterReceiptService.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<WaterReceiptRestResponse> put(@PathVariable Integer id, @RequestBody WaterReceiptDto request){
        return waterReceiptService.update(id, request);
    }

    @PostMapping("/cancelled")
    public ResponseEntity<WaterReceiptDto> receiptCancelled (@RequestBody WaterReceiptDto request){
        return ResponseEntity.ok(waterReceiptService.createCancelled(request));
    }

    /*@Operation(summary = "Crea persona, direccion y usuario")
    @PostMapping(path = "/setUser")
    public ResponseEntity<WaterUserDto> setUser (@Valid @RequestBody WaterUserDto request){
        return ResponseEntity.ok(waterUserService.create(request));
    }*/
}
