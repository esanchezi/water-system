-- ============================================================================
-- V003 - El USUARIO es la fuente del giro, donde se vende y la ocupacion del
--        local. El local solo guarda esos datos cuando NO tiene usuario.
--
-- Ejecutar DESPUES de reiniciar el backend con la version nueva.
-- En DBeaver: ejecutar como script (Alt+X), pero REVISA los resultados de cada
-- SELECT antes de seguir con el siguiente bloque.
-- Es re-ejecutable: el paso 3 solo copia cuando el local todavia tiene el dato.
-- ============================================================================


-- ---------------------------------------------------------------------------
-- 1. REVISION (solo lectura): locales con usuario, lo del local vs lo del usuario
-- ---------------------------------------------------------------------------
SELECT n.usuario_negocio_id            AS local_id,
       n.nombre                        AS local,
       u.no_usuario                    AS usuario,
       gl.nombre                       AS giro_del_local,
       gu.nombre                       AS giro_del_usuario,
       n.tiene_local                   AS tiene_local_del_local,
       u.tiene_local                   AS tiene_local_del_usuario,
       n.tipo_ocupacion                AS ocupacion_del_local,
       u.inmueble_renta                AS es_renta_del_usuario,
       u.habita_domicilio              AS habita_del_usuario,
       u.es_negocio                    AS es_negocio_del_usuario
FROM agua_usuario_negocio n
JOIN agua_usuario u              ON u.agua_usuario_id = n.agua_usuario_id
LEFT JOIN catalogo_opciones gl   ON gl.catalogo_opciones_id = n.giro_id
LEFT JOIN catalogo_opciones gu   ON gu.catalogo_opciones_id = u.giro_negocio_id
WHERE n.estatus = 1
ORDER BY u.no_usuario;


-- ---------------------------------------------------------------------------
-- 2. REVISION (solo lectura): usuarios responsables de MAS de un local activo
--    (debe regresar 0 filas: un usuario, un local). Si regresa filas, deja
--    un solo local por usuario (dando de baja el otro) antes de seguir.
-- ---------------------------------------------------------------------------
SELECT n.agua_usuario_id, u.no_usuario, COUNT(*) AS locales
FROM agua_usuario_negocio n
JOIN agua_usuario u ON u.agua_usuario_id = n.agua_usuario_id
WHERE n.estatus = 1
GROUP BY n.agua_usuario_id, u.no_usuario
HAVING COUNT(*) > 1;


-- ---------------------------------------------------------------------------
-- 3. MIGRACION: lo que se capturo en el local pasa a la ficha del usuario.
--    - Es un negocio = si, giro y donde se vende vienen del local.
--    - Ocupacion: RENTADO -> Es renta = si; USUARIO -> Es renta = no.
--    - Habita domicilio = no para todo usuario ligado a un local: en un local
--      no se habita (el usuario del local es solo del local).
--    Solo copia cuando el local todavia tiene el dato (re-ejecutable).
-- ---------------------------------------------------------------------------
START TRANSACTION;

UPDATE agua_usuario u
JOIN agua_usuario_negocio n ON n.agua_usuario_id = u.agua_usuario_id AND n.estatus = 1
SET u.es_negocio = 1
WHERE n.giro_id IS NOT NULL OR n.tiene_local IS NOT NULL OR n.tipo_ocupacion IS NOT NULL;

UPDATE agua_usuario u
JOIN agua_usuario_negocio n ON n.agua_usuario_id = u.agua_usuario_id AND n.estatus = 1
SET u.giro_negocio_id = n.giro_id
WHERE n.giro_id IS NOT NULL;

UPDATE agua_usuario u
JOIN agua_usuario_negocio n ON n.agua_usuario_id = u.agua_usuario_id AND n.estatus = 1
SET u.tiene_local = n.tiene_local
WHERE n.tiene_local IS NOT NULL;

UPDATE agua_usuario u
JOIN agua_usuario_negocio n ON n.agua_usuario_id = u.agua_usuario_id AND n.estatus = 1
SET u.inmueble_renta = 1
WHERE n.tipo_ocupacion = 'RENTADO';

UPDATE agua_usuario u
JOIN agua_usuario_negocio n ON n.agua_usuario_id = u.agua_usuario_id AND n.estatus = 1
SET u.inmueble_renta = 0
WHERE n.tipo_ocupacion = 'USUARIO';

UPDATE agua_usuario u
JOIN agua_usuario_negocio n ON n.agua_usuario_id = u.agua_usuario_id AND n.estatus = 1
SET u.habita_domicilio = 0;

-- Con usuario, el local ya no guarda copias (evita datos que se contradigan).
UPDATE agua_usuario_negocio
SET giro_id = NULL, tiene_local = NULL, tipo_ocupacion = NULL
WHERE agua_usuario_id IS NOT NULL AND estatus = 1;

COMMIT;


-- ---------------------------------------------------------------------------
-- 4. LIMPIEZA: el titular del local ya no se usa (el adeudo no cambia el nivel).
--    Si marca error porque la columna ya no existe, ignorarlo.
-- ---------------------------------------------------------------------------
ALTER TABLE agua_usuario_negocio DROP COLUMN titular_usuario_id;


-- ---------------------------------------------------------------------------
-- 5. VERIFICACION (solo lectura): cada local con usuario debe salir con giro,
--    "tiene local" y es_negocio = 1 en la ficha del usuario.
-- ---------------------------------------------------------------------------
SELECT n.nombre AS local, u.no_usuario AS usuario, u.es_negocio,
       gu.nombre AS giro, u.tiene_local, u.inmueble_renta AS es_renta, u.habita_domicilio AS habita,
       n.giro_id AS giro_en_local_debe_ser_null
FROM agua_usuario_negocio n
JOIN agua_usuario u            ON u.agua_usuario_id = n.agua_usuario_id
LEFT JOIN catalogo_opciones gu ON gu.catalogo_opciones_id = u.giro_negocio_id
WHERE n.estatus = 1
ORDER BY u.no_usuario;


-- ---------------------------------------------------------------------------
-- 6. OPCIONAL - TOMA de los usuarios de local que usan agua propia
--    Un local con "baño o llave" tiene toma. Primero mira las opciones de
--    estatus de toma que existen para elegir la que corresponde:
-- ---------------------------------------------------------------------------
SELECT o.catalogo_opciones_id, o.nombre
FROM catalogo_opciones o
JOIN catalogo c ON c.catalogo_id = o.catalogo_id
WHERE c.clave = 'ESTATUS_TOMA' AND o.estatus = 1;

-- Marca "Tiene toma" en los usuarios de locales con agua propia (ya migrados,
-- el uso de agua sigue en el local). Quita el comentario para ejecutarlo.
-- UPDATE agua_usuario u
-- JOIN agua_usuario_negocio n ON n.agua_usuario_id = u.agua_usuario_id AND n.estatus = 1
-- SET u.tiene_toma = 1
-- WHERE n.uso_agua = 'TIENE_BANO_O_LLAVE';

-- Y el estatus de toma (cambia :ESTATUS_ID por el id que elegiste arriba):
-- UPDATE agua_usuario u
-- JOIN agua_usuario_negocio n ON n.agua_usuario_id = u.agua_usuario_id AND n.estatus = 1
-- SET u.estatus_toma = :ESTATUS_ID
-- WHERE n.uso_agua = 'TIENE_BANO_O_LLAVE' AND u.estatus_toma IS NULL;
