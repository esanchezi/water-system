package com.mx.uvas.watersystem.services;

import com.mx.uvas.watersystem.dto.AguaUsuarioSearchDTO;
import com.mx.uvas.watersystem.dto.WaterUserDto;
import com.mx.uvas.watersystem.dto.WaterUserUsoDto;
import com.mx.uvas.watersystem.response.WaterUserBasicRestResponse;
import com.mx.uvas.watersystem.response.WaterUserDetailsRestResponse;
import com.mx.uvas.watersystem.response.WaterUserRestResponse;
import org.springframework.http.ResponseEntity;

import java.util.List;

public interface IWaterUserService {
    ResponseEntity<WaterUserRestResponse> search();

    ResponseEntity<WaterUserBasicRestResponse> getListUsers();

    ResponseEntity<WaterUserRestResponse> findByNoUser(Integer noUser);

    ResponseEntity<WaterUserDetailsRestResponse> findByIdUserDetails(Integer aguaUsuarioId);
    ResponseEntity<WaterUserRestResponse> findByPersonaId(Integer personaId);

    ResponseEntity<WaterUserRestResponse> findByNombre(String nombre);

    ResponseEntity<WaterUserRestResponse> findByStreet(String calle);

    ResponseEntity<WaterUserRestResponse> findByNombreApp(String nombre,String app);

    WaterUserDto create(WaterUserDto request);

    WaterUserDto updateUserDataOnly(WaterUserDto dto);

    List<AguaUsuarioSearchDTO> searchUsers(String term);

    // Siguiente número de usuario consecutivo (sin contar los 10000 o más).
    Integer siguienteNoUsuario();

    // Siguiente N de usuario para usuarios con corte (10001 en adelante).
    Integer siguienteNoUsuarioCorte();

    ResponseEntity<WaterUserRestResponse> assignHouse(Integer aguaUsuarioId, Integer casaId);

    ResponseEntity<WaterUserRestResponse> unassignHouse(Integer aguaUsuarioId);

    ResponseEntity<WaterUserRestResponse> updateUso(Integer aguaUsuarioId, WaterUserUsoDto dto);

    // grupoId nulo desvincula al usuario de cualquier grupo.
    ResponseEntity<WaterUserRestResponse> assignGroup(Integer aguaUsuarioId, Integer grupoId);
}
