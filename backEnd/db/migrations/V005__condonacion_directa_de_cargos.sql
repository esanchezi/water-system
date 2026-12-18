-- V005: condonación directa de cargos (sin convenio).
--
-- Con ddl-auto=update Hibernate crea la tabla solo al arrancar; este script
-- queda como registro versionado. Es seguro correrlo más de una vez.
--
-- Baja el saldo del cargo igual que un abono, pero no es ingreso ni lleva
-- recibo. Las observaciones son obligatorias (se valida en el servicio).

CREATE TABLE IF NOT EXISTS agua_usuario_cargo_condonacion (
    condonacion_id          INT AUTO_INCREMENT PRIMARY KEY,
    agua_usuario_cargo_id   INT NOT NULL,
    monto                   DOUBLE NOT NULL,
    observaciones           VARCHAR(500) NOT NULL,
    fecha                   DATETIME NULL,
    estatus                 INT NOT NULL DEFAULT 1,
    user_id_add             INT NULL,
    date_add                DATETIME NULL,
    user_id_update          INT NULL,
    date_update             DATETIME NULL,
    CONSTRAINT fk_cargo_condonacion_cargo FOREIGN KEY (agua_usuario_cargo_id) REFERENCES agua_usuario_cargo (agua_usuario_cargo_id)
);

CREATE INDEX idx_cargo_condonacion_cargo ON agua_usuario_cargo_condonacion (agua_usuario_cargo_id, estatus);
