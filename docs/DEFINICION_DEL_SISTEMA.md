# Definición del sistema — Agua Potable "Los López"

Documento de referencia: qué hace el sistema, cómo está organizado y qué reglas aplica.
Última actualización: 10 dic. 2026 (rama `feature/alta-locales-negocios`).

---

## 1. Qué es

Sistema de administración del comité de agua potable de la colonia Los López (León, Gto.). Lleva el padrón de usuarios y casas, los cobros y recibos, los adeudos (aportación de luz, cargos, mantenimiento), las cartas y avisos del comité, los egresos, la red de distribución (pozo, tramos y válvulas) y un mapa de casas.

**Tecnología:** backend Spring Boot + JPA + MySQL (`los_lopez_db`), frontend Angular + Angular Material + Google Maps. Rutas con hash (`#/dashboard/...`).

---

## 2. Conceptos clave

| Concepto | Qué es |
|---|---|
| **Persona** | Ser humano (nombre, apellidos). Puede tener o no usuario. |
| **Usuario** (`agua_usuario`) | Una toma / cuenta de agua. Tiene N° de usuario, cuota, frecuencia de pago, estatus del comité (activo, baja, corte…), casa y grupo. N° 0 = propuesto, aún no registrado. N° 10001+ = usuarios con corte. |
| **Casa** (`agua_casa`) | Domicilio físico: calle, N° (con lado D/I), coordenadas, tipo (CASA / TERRENO), sin toma, vista de Street View y fotos. Una casa tiene varios usuarios. |
| **Grupo** | Conjunto de tomas que paga una misma persona o familia. |
| **Local / negocio** | Pertenece a una casa (expediente); el usuario responsable es opcional. Datos de cuota por nivel en `agua_usuario_negocio` (con `casa_id`). |
| **Catálogos** (`catalogo` / `catalogo_opciones`) | Listas configurables (calles, secciones, giros, estatus, niveles…). Una opción puede apuntar a otra (`zona_id`): calle → sección, giro → grupo. |

---

## 3. Módulos

### Operación
- **Casas:** lista con filtros (sección, calle, lado, N°, nombre), usuarios por casa desplegables, alta/edición, detalle con acordeones (usuarios con color por adeudo, mapa, fotos, negocios, preregistros, historial de responsable de pago).
- **Mapa de casas:** pin por casa — rojo (debe), verde (al corriente), negro (corte), gris (sin usuario), café (sin toma), arena/lote (terreno); insignia naranja `!` = pendientes de registro; insignia morada = negocio con cuota dentro de la casa; pin morado de tienda = local con punto propio. Filtros: Todas, Deben, Al corriente, Sin usuario, Pendientes, Terrenos, Cortes, Sin toma, Negocios; filtros por sección, calle y lado; búsqueda por persona o grupo. Puntos de referencia (escuela, pozo, templo, jardín). Alta de casa y de negocio desde el mapa. Street View con tarjeta de la casa al frente.
- **Grupos, Personas, Preregistro, Censo.**
- **Red de distribución:** pozos, tramos (con horarios y trazo), cajas de válvulas y válvulas (con fotos), segmentos de tubería, registro de suministro.

### Usuarios y pagos
- **Usuarios / ficha de usuario:** datos, cuota y frecuencia, uso (domicilio, negocio, renta), alertas al abrir (adeudo de la casa, avisos pendientes, preregistro), adeudo por año, cargos, convenios, recibos con edición.
- **Pagos (recibos):** captura de recibo con conceptos (aportación de luz por año, mantenimiento, multas, etc.), folio, cancelación, convenio desde el recibo.
- **Historial:** búsqueda por folio, nombre o dirección.
- **Revisión de recibos, Convenios, Deudores, Valores generales.**
- **Cuotas:** cuota por uso y tipo de usuario con montos por año (`cuota`, `cuota_monto`).
- **Cuota de negocios:** montos por nivel y reglas (ver §5).

### Cartas y avisos del comité (cada una con folio, PDF, entrega, firma y fotos)
Aviso de adeudo (ciclos: primero, segundo, tercero/corte), Informativo de adeudo, Aviso de bomba, Aviso de medidor, Aviso de padrón, Responsable de pago, Aviso general (con hojas de firma y enterados por usuario), Aviso del Comité (carta general), Renuncia temporal, y Buscar folio en todos los tipos.

### Finanzas
- **Egresos:** vales (nivel 1), gastos/líneas (nivel 2) y desglose (nivel 3); edición de vales y gastos; **Proyectos** para agrupar gastos (informativo, no afecta saldos); egresos ligados a usuarios (cortes pagados).
- **Totales por año y Resumen anual** con saldo de caja mes a mes.

### Administración
Catálogos, configuración (nombre del comité), cuentas del sistema (roles; los de rol USUARIO1 no ven Finanzas).

---

## 4. Adeudo (cómo se calcula)

- **Adeudo de un usuario** = aportación de luz por año pendiente + interés moratorio + cargos activos con saldo (multas, mano de obra, insumos, avisos; se excluye "Mantenimiento de cajón") + mantenimiento pendiente.
- **Mantenimiento pendiente:** se calcula por la ausencia del pago "Mtto" en recibos, solo para los años adeudados (`ANIOS_MANTENIMIENTO`).
- **Adeudo de la casa** = suma de sus usuarios activos. Los usuarios en baja se listan pero no suman.
- **Color:** rojo = debe, verde = al corriente, gris = baja. Aparece en el encabezado de la casa, en cada acordeón de usuario y en el mapa.
- **Cooperaciones y cargos extra** no se aplican en masa: se crean por usuario (cargo o recibo). Lo único que cae a todos los usuarios activos con casa es la aportación de luz.

---

## 5. Cuota de negocios por nivel

El local pertenece a una casa; el usuario responsable es opcional. Datos de cuota en `agua_usuario_negocio` (`casa_id`, `nombre`, `agua_usuario_id` opcional).

**Niveles (mensual; anual = mensual × 12; los montos se editan en la pantalla "Cuota de negocios"):**
0 Exento $0 · 1 $25 · 2 $35 · 3 $50 · 4 $100 · 5 $150 · Especial (por acuerdo de asamblea).

**El grupo del giro y el tamaño dicen cuánto paga.** Si el negocio es del mismo usuario (ya paga su cuota de casa) recibe apoyo de un nivel menos, siempre que esté **al corriente** (adeudo de la casa del titular = 0). Alto consumo y Especial no tienen apoyo.

| Grupo | Giros (ejemplos) | Rentado | Del usuario |
|---|---|---|---|
| BAJO | papelería, abarrotes, estética, ferretería, farmacia… | 1 | 0 |
| MEDIO | florería, taller mecánico, dentista, gimnasio… | 2 | 1 |
| COMIDA, no abre diario | tacos, fonda, panadería… | 1 | 1 |
| COMIDA, diario, chico | | 2 | 1 |
| COMIDA, diario, grande | | 3 | 2 |
| ALTO_CONSUMO chico | carnicería, pollería, pescadería, tortillería | 4 | 4 |
| ALTO_CONSUMO grande | | 5 | 5 |
| ESPECIAL | lavandería, autolavado, purificadora | E | E |

**Formulario "Agregar negocio" (9 pasos):** 1) nombre del local y usuario responsable (opcional) · 2) local en la calle o se vende desde la casa · 3) ¿usa agua del comité? (tiene baño/llave, comparte con el usuario, no usa → sin servicio, nivel 0) · 4) giro (muestra su grupo) · 5) rentado o del usuario (+ titular) · 6) ¿abre diario? (solo COMIDA) · 7) tamaño chico/grande (solo COMIDA diario y ALTO_CONSUMO) · 8) nivel sugerido, mensual y anual, en vivo · 9) cuota especial opcional con **motivo obligatorio**.

**Cuota de hoy:** si el negocio es del usuario y el titular tiene adeudo, se cobra el nivel de "Rentado" mientras no esté al corriente. Se calcula al momento sin modificar el registro. No aplica a cuotas especiales.

**Punto propio del local:** un negocio puede tener su propio punto en el mapa (por ejemplo en la carretera) y seguir ligado a la casa o expediente de otra calle. En el diálogo se marca "El local está en otro punto" y se arrastra el marcador. En el mapa de casas se dibuja como pin morado de tienda (casilla "Locales"); al hacer clic abre el globo de su casa con los datos del local. Si no tiene punto propio, se ve como insignia morada en la casa. Datos: `lat` y `lng` en `agua_usuario_negocio`; `GET /negocio/mapa`.

**Estado actual:** el sistema calcula y muestra la cuota; **todavía no genera cargos ni la sugiere en el recibo.**

**Consulta:** menú Operación → Locales y negocios (lista con filtros y detalle por local; color rojo/verde/gris según el adeudo del responsable). **Un usuario existente que es negocio** se convierte con el ícono de tiendita en su casa.

**Dónde se da de alta:** botón **Nuevo negocio** en la barra del mapa (elige la casa), enlace **+ Agregar negocio** en el globo de la casa fijada y en la tarjeta de Street View, y acordeón **Negocios** en el detalle de la casa.

---

## 6. Datos (tablas principales)

- **Padrón:** `persona`, `direccion`, `agua_usuario`, `agua_casa`, `agua_casa_foto`, `agua_grupo`, `agua_preregistro`, `agua_usuario_censo`, `agua_responsable_pago`.
- **Cobro:** `agua_recibo`, `agua_recibo_pago`, `agua_recibo_historial`, `agua_recibo_revision`, `agua_usuario_pago_anual`, `agua_usuario_cargo`, `agua_usuario_cargo_pago`, `agua_convenio`, `agua_convenio_cargo`, `cuota`, `cuota_monto`, `agua_valor_general`.
- **Negocios:** `agua_usuario_negocio`, `nivel_cuota_monto`, `regla_nivel_negocio`.
- **Cartas y avisos:** `agua_aviso_*` (adeudo, informativo, bomba, medidor, padrón, comité, general y sus fotos/enterados), `agua_renuncia_temporal`, `agua_usuario_aviso`, `agua_usuario_revision`.
- **Finanzas:** `agua_egresos`, `agua_egreso_usuario`, `agua_proyecto`.
- **Red:** `agua_pozo`, `agua_tramo`, `agua_tramo_horario`, `agua_tramo_valvula`, `agua_caja_valvula`, `agua_valvula`, `agua_segmento_tuberia`, `agua_registro_suministro`, `agua_punto_referencia`.
- **Sistema:** `catalogo`, `catalogo_opciones`, `agua_configuracion`, `sistema_usuario`, `users`, `user_roles`.
- Tablas heredadas sin uso activo: `casa`, `casa_familia`, `familia`, `familia_integrante`, `tramite`, `asamblea*`.

---

## 7. Convenciones técnicas

- **Git Flow:** `feature/*` → `dev` → `main`. Autor de commits: Elizabeth Sánchez.
- **Base de datos:** `spring.jpa.hibernate.ddl-auto=update` crea tablas y columnas; **no hay Flyway**. Los datos sembrados y correcciones van en scripts SQL versionados (`backEnd/db/migrations/V001__...sql`) y se ejecutan a mano. Otros scripts de apoyo en `frontEnd/src/app/qrys/`.
- **Bajas lógicas:** `estatus = 0`, nunca se borra.
- **Backend:** respuestas con `RestResponse` / `BaseRestResponse` (`data` + `metadata`, código "00" = ok), servicios `@Transactional`, usuario actual con `CurrentUserService`.
- **Frontend:** servicios con `environment.apiUrl`, componentes con `inject()`, catálogos con `getOptionsByClave()` (sin IDs fijos), SweetAlert para confirmaciones, enlaces en pestaña nueva con `window.location.pathname + '#' + ...`.
- **MySQL:** usar `LIKE` (no `ILIKE`).
- **Verificación del frontend:** `cd frontEnd && npx ngc -p tsconfig.app.json --noEmit`.

---

## 8. Pendientes conocidos

- Cuota de negocios: generar cargos automáticos y sugerirla en el recibo; alta de usuario nuevo desde el diálogo; campo de nombre del negocio.
- Red de distribución: asignar casas a tramos (por cercanía al trazo y lado), con reporte de casas, tomas y personas por tramo; faltan horarios de los tramos 14 y 16, capacidad del pozo y la relación válvula ↔ tramo.
- Renumeración automática de casas al insertar una en medio (con confirmación).
- Ajustar la ubicación del pin de una casa desde Street View.
