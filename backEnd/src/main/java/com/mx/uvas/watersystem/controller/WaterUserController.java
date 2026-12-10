package com.mx.uvas.watersystem.controller;

import com.mx.uvas.watersystem.dto.AguaUsuarioSearchDTO;
import com.mx.uvas.watersystem.dto.WaterUserDto;
import com.mx.uvas.watersystem.dto.WaterUserUsoDto;
import com.mx.uvas.watersystem.response.WaterUserBasicRestResponse;
import com.mx.uvas.watersystem.response.WaterUserDetailsRestResponse;
import com.mx.uvas.watersystem.response.WaterUserRestResponse;
import com.mx.uvas.watersystem.services.IWaterUserService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(path = "/api/v1/waterUser" )
@AllArgsConstructor
public class WaterUserController {

    private final IWaterUserService waterUserService;

    @GetMapping("/")
    public ResponseEntity<WaterUserRestResponse> searchUsers() {
        return waterUserService.search();
    }

    @GetMapping("/getListUsers/")
    public ResponseEntity<WaterUserBasicRestResponse> getListUsers() {
        return waterUserService.getListUsers();
    }

    @GetMapping("/findByNoUser/{noUser}")
    public ResponseEntity<WaterUserRestResponse> findByNoUser(@PathVariable Integer noUser) {
        return waterUserService.findByNoUser(noUser);
    }

    // Sugerencia de N° de usuario para el alta: último registrado + 1, sin
    // contar los números de 10000 en adelante.
    @GetMapping("/siguienteNoUsuario")
    public Integer siguienteNoUsuario() {
        return waterUserService.siguienteNoUsuario();
    }

    // Sugerencia para usuarios con corte: ultimo >= 10000 + 1.
    @GetMapping("/siguienteNoUsuarioCorte")
    public Integer siguienteNoUsuarioCorte() {
        return waterUserService.siguienteNoUsuarioCorte();
    }

    @GetMapping("/search")
    public List<AguaUsuarioSearchDTO> searchUsers(@RequestParam String term) {
        return waterUserService.searchUsers(term);
    }

    @GetMapping("/details/{idUsuario}")
    public ResponseEntity<WaterUserDetailsRestResponse> getUserDetails(@PathVariable Integer idUsuario) {
        return waterUserService.findByIdUserDetails(idUsuario);
    }

    @GetMapping("/findByPersonaId/{personaId}")
    public ResponseEntity<WaterUserRestResponse> findByIdPersona(@PathVariable Integer personaId) {
        return waterUserService.findByPersonaId(personaId);
    }
    @GetMapping("/findByNombre/{nombre}")
    public ResponseEntity<WaterUserRestResponse> findByNombre(@PathVariable String nombre) {
        return waterUserService.findByNombre(nombre);
    }

    @GetMapping("/findByStreet/{calle}")
    public ResponseEntity<WaterUserRestResponse> findByStreet(@PathVariable String calle) {
        return waterUserService.findByStreet(calle);
    }

    @GetMapping("/findByNombreApp/{nombre}/{app}")
    public ResponseEntity<WaterUserRestResponse> findByNombreApp(@PathVariable String nombre,@PathVariable String app) {
        return waterUserService.findByNombreApp(nombre,app);
    }

    @Operation(summary = "Crea persona, direccion y usuario")
    @PostMapping(path = "/setUser")
    public ResponseEntity<WaterUserDto> setUser (@Valid @RequestBody WaterUserDto request){
        return ResponseEntity.ok(waterUserService.create(request));
    }

    @Operation(summary = "Modificar datos del usuario (excepto persona y dirección)")
    @PutMapping("/updateUserInfo")
    public ResponseEntity<Void> updateUserInfo(@Valid @RequestBody WaterUserDto request) {
        waterUserService.updateUserDataOnly(request);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Asignar una casa existente a un usuario")
    @PutMapping("/{aguaUsuarioId}/house/{casaId}")
    public ResponseEntity<WaterUserRestResponse> assignHouse(@PathVariable Integer aguaUsuarioId, @PathVariable Integer casaId) {
        return waterUserService.assignHouse(aguaUsuarioId, casaId);
    }

    @Operation(summary = "Quitar la casa asignada a un usuario (sin borrar al usuario)")
    @DeleteMapping("/{aguaUsuarioId}/house")
    public ResponseEntity<WaterUserRestResponse> unassignHouse(@PathVariable Integer aguaUsuarioId) {
        return waterUserService.unassignHouse(aguaUsuarioId);
    }

    @Operation(summary = "Actualizar solo la clasificación de uso (toma, habita/renta, negocio)")
    @PutMapping("/{aguaUsuarioId}/uso")
    public ResponseEntity<WaterUserRestResponse> updateUso(@PathVariable Integer aguaUsuarioId, @Valid @RequestBody WaterUserUsoDto dto) {
        return waterUserService.updateUso(aguaUsuarioId, dto);
    }

    @Operation(summary = "Asignar (o quitar, sin mandar grupoId) el grupo de un usuario existente")
    @PutMapping("/{aguaUsuarioId}/group")
    public ResponseEntity<WaterUserRestResponse> assignGroup(
            @PathVariable Integer aguaUsuarioId,
            @RequestParam(required = false) Integer grupoId
    ) {
        return waterUserService.assignGroup(aguaUsuarioId, grupoId);
    }

}
