package com.mx.uvas.watersystem.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

// Local / negocio ligado a una CASA (expediente) con su cuota por nivel. El
// usuario es opcional (responsable); un local puede no tener usuario.
@Entity
@Table(name = "agua_usuario_negocio")
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class UsuarioNegocioEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1905122041950256603L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer usuarioNegocioId;

    // Casa o expediente a la que pertenece el local.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "casa_id")
    private WaterHouseEntity casa;

    // Nombre o referencia del local (ej. "Tacos de Pablo", "Local 2 Santa Ana").
    private String nombre;

    // Usuario responsable del local (opcional, maximo un local por usuario).
    // Si hay usuario, el giro, donde se vende y la ocupacion salen de SU ficha
    // (ver NegocioDatosUsuario) y las tres columnas de abajo se dejan nulas.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "agua_usuario_id")
    private WaterUserEntity waterUser;

    // Solo para locales SIN usuario (con usuario se toma de su ficha).
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"zona", "catalog", "hibernateLazyInitializer", "handler"})
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "giro_id")
    private CatalogOptionsEntity giro;

    // true = local en la calle; false = se vende desde la misma casa. Solo sin usuario.
    private Boolean tieneLocal;

    // TIENE_BANO_O_LLAVE | COMPARTE_USUARIO | NO_USA
    private String usoAgua;
    // RENTADO | USUARIO. Solo sin usuario.
    private String tipoOcupacion;
    private Boolean abreDiario;
    // CHICO | GRANDE
    private String tamano;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "nivel_sugerido_id")
    private CatalogOptionsEntity nivelSugerido;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "nivel_asignado_id")
    private CatalogOptionsEntity nivelAsignado;

    // Punto propio del local en el mapa (puede estar en otra calle que la casa).
    private Double lat;
    private Double lng;

    private Double montoEspecial;
    private String motivoAjuste;
    private LocalDateTime fechaAlta;

    @Builder.Default
    private Integer estatus = 1;
    private Integer userIdAdd;
    private LocalDateTime dateAdd;
    private Integer userIdUpdate;
    private LocalDateTime dateUpdate;
}
