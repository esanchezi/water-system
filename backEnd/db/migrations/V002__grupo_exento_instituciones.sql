-- V002 -- Grupo EXENTO (instituciones y espacios publicos) con cuota nivel 0.
-- Para escuelas, kinder, templo, deportiva, etc.: al elegir uno de estos giros en
-- "Agregar negocio" el nivel sugerido es 0 (exento) y sale gris "No aplica pago".
-- Ejecutar DESPUES de V001. Es seguro re-ejecutarlo.

SET @cat_grupo := (SELECT catalogo_id FROM catalogo WHERE clave = 'GRUPO_GIRO' LIMIT 1);
SET @cat_nivel := (SELECT catalogo_id FROM catalogo WHERE clave = 'NIVEL_CUOTA' LIMIT 1);
SET @cat_giro  := (SELECT catalogo_id FROM catalogo WHERE clave = 'NEGOCIO' LIMIT 1);

-- Grupo EXENTO
INSERT INTO catalogo_opciones (catalogo_id, nombre, descripcion, estatus, date_add)
SELECT @cat_grupo, 'EXENTO', 'Institucion o espacio publico, exento de cuota', 1, NOW()
WHERE NOT EXISTS (SELECT 1 FROM catalogo_opciones o WHERE o.catalogo_id = @cat_grupo AND o.nombre = 'EXENTO');

-- Regla: siempre nivel 0 (rentado y del usuario)
INSERT INTO regla_nivel_negocio (grupo_id, frecuencia, tamano, nivel_rentado_id, nivel_usuario_id, estatus)
SELECT g.catalogo_opciones_id, 'NO_APLICA', 'NO_APLICA', n.catalogo_opciones_id, n.catalogo_opciones_id, 1
FROM catalogo_opciones g
JOIN catalogo_opciones n ON n.catalogo_id = @cat_nivel AND n.nombre = '0'
WHERE g.catalogo_id = @cat_grupo AND g.nombre = 'EXENTO'
  AND NOT EXISTS (SELECT 1 FROM regla_nivel_negocio x WHERE x.grupo_id = g.catalogo_opciones_id);

-- Giros del grupo EXENTO (agrega los que falten)
DROP TEMPORARY TABLE IF EXISTS tmp_giro_ex;
CREATE TEMPORARY TABLE tmp_giro_ex (giro VARCHAR(100));
INSERT INTO tmp_giro_ex VALUES
 ('Kínder'),('Escuela primaria'),('Escuela secundaria'),('Templo'),('Deportiva'),('Jardín / parque'),('Espacio público');

UPDATE catalogo_opciones o
JOIN tmp_giro_ex t ON LOWER(o.nombre) = LOWER(t.giro)
JOIN catalogo_opciones g ON g.catalogo_id = @cat_grupo AND g.nombre = 'EXENTO'
SET o.zona_id = g.catalogo_opciones_id
WHERE o.catalogo_id = @cat_giro AND o.zona_id IS NULL;

INSERT INTO catalogo_opciones (catalogo_id, nombre, estatus, zona_id, date_add)
SELECT @cat_giro, t.giro, 1, g.catalogo_opciones_id, NOW()
FROM tmp_giro_ex t
JOIN catalogo_opciones g ON g.catalogo_id = @cat_grupo AND g.nombre = 'EXENTO'
WHERE NOT EXISTS (SELECT 1 FROM catalogo_opciones o WHERE o.catalogo_id = @cat_giro AND LOWER(o.nombre) = LOWER(t.giro));
DROP TEMPORARY TABLE tmp_giro_ex;
