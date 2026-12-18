package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;

// Monto mensual de cada nivel de cuota de negocio (catálogo NIVEL_CUOTA).
// Solo se guarda el mensual; el anual es mensual x 12. "orden" permite
// calcular "un nivel menos" (apoyo) sin depender de IDs ni nombres; el nivel
// Especial (por acuerdo de asamblea) no tiene orden ni monto fijo.
@Entity
@Table(name = "nivel_cuota_monto")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class NivelCuotaMontoEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950256601L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer nivelCuotaMontoId;

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"zona", "catalog", "hibernateLazyInitializer", "handler"})
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "nivel_id")
    private CatalogOptionsEntity nivel;

    // 0..5; null para el nivel Especial.
    private Integer orden;
    // null para el nivel Especial (se captura monto especial por negocio).
    private Double montoMensual;
    private Integer vigencia;
    @Builder.Default
    private Integer estatus = 1;
}
