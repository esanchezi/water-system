package com.mx.uvas.watersystem.repositories;

import com.mx.uvas.watersystem.model.LecturaMedidorEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ILecturaMedidorRepository extends JpaRepository<LecturaMedidorEntity, Integer> {

    List<LecturaMedidorEntity> findByEstatusOrderByFechaLecturaDescLecturaMedidorIdDesc(Integer estatus);

    List<LecturaMedidorEntity> findByEstatusAndFechaLecturaBetweenOrderByFechaLecturaDescLecturaMedidorIdDesc(
            Integer estatus, LocalDate desde, LocalDate hasta);

    List<LecturaMedidorEntity> findByWaterUser_AguaUsuarioIdAndEstatusOrderByFechaLecturaDescLecturaMedidorIdDesc(
            Integer aguaUsuarioId, Integer estatus);
}
