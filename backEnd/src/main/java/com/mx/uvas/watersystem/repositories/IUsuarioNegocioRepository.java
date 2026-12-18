package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.UsuarioNegocioEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IUsuarioNegocioRepository extends JpaRepository<UsuarioNegocioEntity, Integer> {
    List<UsuarioNegocioEntity> findByEstatus(Integer estatus);

    List<UsuarioNegocioEntity> findByCasa_CasaIdAndEstatus(Integer casaId, Integer estatus);

    // Un usuario es responsable de un solo local.
    java.util.Optional<UsuarioNegocioEntity> findFirstByWaterUser_AguaUsuarioIdAndEstatus(Integer aguaUsuarioId, Integer estatus);
}
