-- V001 -- Negocios: niveles de cuota, reglas y grupos de giro (MySQL).
-- El negocio sigue siendo un usuario (agua_usuario.es_negocio = 1).
-- Ejecutar UNA vez, DESPUES de arrancar el backend con la rama nueva
-- (ddl-auto=update crea nivel_cuota_monto, regla_nivel_negocio y
-- agua_usuario_negocio). Es seguro re-ejecutarlo: no duplica datos.
-- Los montos son mensuales; el anual = mensual x 12. Se editan desde la
-- pantalla de niveles y reglas.

SET @vig := YEAR(CURDATE());

-- 1. Catalogos nuevos -------------------------------------------------------
INSERT INTO catalogo (clave, nombre, descripcion, estatus, date_add)
SELECT 'GRUPO_GIRO', 'Grupo de giro de negocio', 'Agrupa los giros para decidir la cuota', 1, NOW()
WHERE NOT EXISTS (SELECT 1 FROM catalogo WHERE clave = 'GRUPO_GIRO');

INSERT INTO catalogo (clave, nombre, descripcion, estatus, date_add)
SELECT 'NIVEL_CUOTA', 'Nivel de cuota de negocio', 'Niveles 0 a 5 y Especial', 1, NOW()
WHERE NOT EXISTS (SELECT 1 FROM catalogo WHERE clave = 'NIVEL_CUOTA');

SET @cat_grupo := (SELECT catalogo_id FROM catalogo WHERE clave = 'GRUPO_GIRO' LIMIT 1);
SET @cat_nivel := (SELECT catalogo_id FROM catalogo WHERE clave = 'NIVEL_CUOTA' LIMIT 1);
SET @cat_giro  := (SELECT catalogo_id FROM catalogo WHERE clave = 'NEGOCIO' LIMIT 1);

-- 2. Grupos y niveles -------------------------------------------------------
INSERT INTO catalogo_opciones (catalogo_id, nombre, descripcion, estatus, date_add)
SELECT @cat_grupo, g.n, g.d, 1, NOW()
FROM (SELECT 'BAJO' n, 'Giro de bajo consumo' d
      UNION ALL SELECT 'MEDIO', 'Giro de consumo medio'
      UNION ALL SELECT 'COMIDA', 'Venta de comida'
      UNION ALL SELECT 'ALTO_CONSUMO', 'Alto consumo (sin apoyo)'
      UNION ALL SELECT 'ESPECIAL', 'Especial, por acuerdo de asamblea') g
WHERE NOT EXISTS (SELECT 1 FROM catalogo_opciones o WHERE o.catalogo_id = @cat_grupo AND o.nombre = g.n);

INSERT INTO catalogo_opciones (catalogo_id, nombre, descripcion, estatus, date_add)
SELECT @cat_nivel, g.n, g.d, 1, NOW()
FROM (SELECT '0' n, 'Nivel 0 - Exento' d
      UNION ALL SELECT '1', 'Nivel 1'
      UNION ALL SELECT '2', 'Nivel 2'
      UNION ALL SELECT '3', 'Nivel 3'
      UNION ALL SELECT '4', 'Nivel 4'
      UNION ALL SELECT '5', 'Nivel 5'
      UNION ALL SELECT 'E', 'Especial (por acuerdo de asamblea)') g
WHERE NOT EXISTS (SELECT 1 FROM catalogo_opciones o WHERE o.catalogo_id = @cat_nivel AND o.nombre = g.n);

-- 3. Montos mensuales por nivel (editables) ---------------------------------
INSERT INTO nivel_cuota_monto (nivel_id, orden, monto_mensual, vigencia, estatus)
SELECT o.catalogo_opciones_id, m.orden, m.monto, @vig, 1
FROM (SELECT '0' n, 0 orden, 0 monto
      UNION ALL SELECT '1', 1, 25
      UNION ALL SELECT '2', 2, 35
      UNION ALL SELECT '3', 3, 50
      UNION ALL SELECT '4', 4, 100
      UNION ALL SELECT '5', 5, 150
      UNION ALL SELECT 'E', NULL, NULL) m
JOIN catalogo_opciones o ON o.catalogo_id = @cat_nivel AND o.nombre = m.n
WHERE NOT EXISTS (SELECT 1 FROM nivel_cuota_monto x WHERE x.nivel_id = o.catalogo_opciones_id AND x.vigencia = @vig);

-- 4. Reglas: grupo + frecuencia + tamano -> nivel (rentado / del usuario) ---
INSERT INTO regla_nivel_negocio (grupo_id, frecuencia, tamano, nivel_rentado_id, nivel_usuario_id, estatus)
SELECT g.catalogo_opciones_id, r.f, r.t, nr.catalogo_opciones_id, nu.catalogo_opciones_id, 1
FROM (SELECT 'BAJO' g, 'NO_APLICA' f, 'NO_APLICA' t, '1' r, '0' u
      UNION ALL SELECT 'MEDIO', 'NO_APLICA', 'NO_APLICA', '2', '1'
      UNION ALL SELECT 'COMIDA', 'NO_DIARIO', 'NO_APLICA', '1', '1'
      UNION ALL SELECT 'COMIDA', 'DIARIO', 'CHICO', '2', '1'
      UNION ALL SELECT 'COMIDA', 'DIARIO', 'GRANDE', '3', '2'
      UNION ALL SELECT 'ALTO_CONSUMO', 'NO_APLICA', 'CHICO', '4', '4'
      UNION ALL SELECT 'ALTO_CONSUMO', 'NO_APLICA', 'GRANDE', '5', '5'
      UNION ALL SELECT 'ESPECIAL', 'NO_APLICA', 'NO_APLICA', 'E', 'E') r
JOIN catalogo_opciones g  ON g.catalogo_id  = @cat_grupo AND g.nombre  = r.g
JOIN catalogo_opciones nr ON nr.catalogo_id = @cat_nivel AND nr.nombre = r.r
JOIN catalogo_opciones nu ON nu.catalogo_id = @cat_nivel AND nu.nombre = r.u
WHERE NOT EXISTS (SELECT 1 FROM regla_nivel_negocio x
                  WHERE x.grupo_id = g.catalogo_opciones_id AND x.frecuencia = r.f AND x.tamano = r.t);

-- 5. Giros: crea los que falten en NEGOCIO y les asigna su grupo (zona_id) ---
DROP TEMPORARY TABLE IF EXISTS tmp_giro;
CREATE TEMPORARY TABLE tmp_giro (giro VARCHAR(100), grupo VARCHAR(50));
INSERT INTO tmp_giro VALUES
 ('Papelería','BAJO'),('Abarrotes','BAJO'),('Estética','BAJO'),('Ferretería','BAJO'),
 ('Reparación de bicicletas','BAJO'),('Ropa / zapatos','BAJO'),('Celulares / recargas','BAJO'),
 ('Regalos','BAJO'),('Mercería','BAJO'),('Farmacia','BAJO'),
 ('Dulcería / botanas empaquetadas','BAJO'),('Herrería','BAJO'),('Carpintería','BAJO'),
 ('Florería','MEDIO'),('Taller mecánico','MEDIO'),('Vulcanizadora','MEDIO'),
 ('Estética canina','MEDIO'),('Dentista','MEDIO'),('Consultorio','MEDIO'),('Gimnasio','MEDIO'),
 ('Tacos','COMIDA'),('Fonda / cocina económica','COMIDA'),('Pollo asado','COMIDA'),
 ('Panadería','COMIDA'),('Botanas preparadas','COMIDA'),('Nevería / paletería','COMIDA'),
 ('Jugos / licuados','COMIDA'),('Hamburguesas','COMIDA'),
 ('Carnicería','ALTO_CONSUMO'),('Pollería','ALTO_CONSUMO'),('Pescadería','ALTO_CONSUMO'),('Tortillería','ALTO_CONSUMO'),
 ('Lavandería','ESPECIAL'),('Autolavado','ESPECIAL'),('Purificadora','ESPECIAL');

-- Giros que ya existian: solo se les asigna el grupo (compara sin importar mayusculas).
UPDATE catalogo_opciones o
JOIN tmp_giro t ON LOWER(o.nombre) = LOWER(t.giro)
JOIN catalogo_opciones g ON g.catalogo_id = @cat_grupo AND g.nombre = t.grupo
SET o.zona_id = g.catalogo_opciones_id
WHERE o.catalogo_id = @cat_giro AND o.zona_id IS NULL;

-- Giros nuevos.
INSERT INTO catalogo_opciones (catalogo_id, nombre, estatus, zona_id, date_add)
SELECT @cat_giro, t.giro, 1, g.catalogo_opciones_id, NOW()
FROM tmp_giro t
JOIN catalogo_opciones g ON g.catalogo_id = @cat_grupo AND g.nombre = t.grupo
WHERE NOT EXISTS (SELECT 1 FROM catalogo_opciones o WHERE o.catalogo_id = @cat_giro AND LOWER(o.nombre) = LOWER(t.giro));
DROP TEMPORARY TABLE tmp_giro;

-- 6. Revision: giros existentes que quedaron SIN grupo (asignarlos a mano
--    desde Catalogos, campo zona/grupo):
SELECT o.catalogo_opciones_id, o.nombre
FROM catalogo_opciones o
WHERE o.catalogo_id = @cat_giro AND o.estatus = 1 AND o.zona_id IS NULL;
