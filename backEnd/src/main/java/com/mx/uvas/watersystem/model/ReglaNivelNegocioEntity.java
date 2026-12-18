package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;

// Regla que decide el nivel de cuota de un negocio según el grupo del giro,
// la frecuencia (solo COMIDA) y el tamaño. nivelRentado aplica si el local
// es rentado; nivelUsuario si es del mismo usuario (ya paga su cuota de
// casa). frecuencia / tamano = "NO_APLICA" significa que esa pregunta no
// cambia el resultado para ese grupo.
@Entity
@Table(name = "regla_nivel_negocio")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class ReglaNivelNegocioEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950256602L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer reglaId;

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"zona", "catalog", "hibernateLazyInitializer", "handler"})
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "grupo_id")
    private CatalogOptionsEntity grupo;

    // NO_APLICA | NO_DIARIO | DIARIO
    private String frecuencia;
    // NO_APLICA | CHICO | GRANDE
    private String tamano;

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"zona", "catalog", "hibernateLazyInitializer", "handler"})
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "nivel_rentado_id")
    private CatalogOptionsEntity nivelRentado;

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"zona", "catalog", "hibernateLazyInitializer", "handler"})
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "nivel_usuario_id")
    private CatalogOptionsEntity nivelUsuario;

    @Builder.Default
    private Integer estatus = 1;
}
