-- V006: "Local en la casa" (local aparte dentro del domicilio donde vive el usuario) y "Sin habitar".
--
-- Con ddl-auto=update Hibernate crea la columna solo al arrancar; este script
-- queda como registro versionado. Solo tiene sentido con tiene_local = 1.
-- Un usuario que habita el domicilio solo puede ligarse a un local si este campo
-- esta en 1; un "Local en la calle" no se habita.

ALTER TABLE agua_usuario ADD COLUMN local_en_domicilio TINYINT(1) NULL;

-- "Sin habitar" (en construccion o vacio): tercera respuesta de "Quien ocupa el inmueble".
-- Con habita_domicilio, inmueble_renta e inmueble_sin_habitar en 0, la pregunta no se ha contestado.
ALTER TABLE agua_usuario ADD COLUMN inmueble_sin_habitar TINYINT(1) NULL;

-- Si el usuario 819 (Hamburguesas) es el caso: vive ahi y su local esta en la casa.
-- UPDATE agua_usuario SET tiene_local = 1, local_en_domicilio = 1 WHERE no_usuario = 819;
