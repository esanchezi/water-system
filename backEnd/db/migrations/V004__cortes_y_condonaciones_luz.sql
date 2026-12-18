-- V004: cortes del servicio y condonaciones de la aportación de luz.
--
-- Con ddl-auto=update Hibernate crea estas tablas solo al arrancar; este script
-- queda como registro versionado y para ambientes donde no se use ese modo.
-- Es seguro correrlo más de una vez (IF NOT EXISTS).
--
-- Corte: desde el mes siguiente al corte y hasta el mes de la reconexión no se
--   calcula cuota de luz (el año del corte se cobra proporcional a los meses
--   transcurridos); la deuda anterior queda congelada.
-- Condonación: año completo, N meses o un monto. El año queda "condonado", no
--   "pagado", y no cuenta como ingreso.

CREATE TABLE IF NOT EXISTS agua_usuario_corte (
    corte_id            INT AUTO_INCREMENT PRIMARY KEY,
    agua_usuario_id     INT NOT NULL,
    fecha_corte         DATE NOT NULL,
    fecha_reconexion    DATE NULL,
    motivo              VARCHAR(255) NULL,
    estatus             INT NOT NULL DEFAULT 1,
    user_id_add         INT NULL,
    date_add            DATETIME NULL,
    user_id_update      INT NULL,
    date_update         DATETIME NULL,
    CONSTRAINT fk_corte_usuario FOREIGN KEY (agua_usuario_id) REFERENCES agua_usuario (agua_usuario_id)
);

CREATE TABLE IF NOT EXISTS agua_usuario_condonacion_luz (
    condonacion_id      INT AUTO_INCREMENT PRIMARY KEY,
    agua_usuario_id     INT NOT NULL,
    anio                INT NOT NULL,
    tipo                VARCHAR(20) NOT NULL,   -- ANIO_COMPLETO | MESES | MONTO
    meses               INT NULL,
    monto               DOUBLE NULL,
    motivo              VARCHAR(30) NOT NULL,   -- CORTE | NEGOCIO_SIN_RENTA | OTRO
    observaciones       VARCHAR(500) NULL,
    fecha               DATE NULL,
    estatus             INT NOT NULL DEFAULT 1,
    user_id_add         INT NULL,
    date_add            DATETIME NULL,
    user_id_update      INT NULL,
    date_update         DATETIME NULL,
    CONSTRAINT fk_condonacion_usuario FOREIGN KEY (agua_usuario_id) REFERENCES agua_usuario (agua_usuario_id)
);

CREATE INDEX idx_corte_usuario ON agua_usuario_corte (agua_usuario_id, estatus);
CREATE INDEX idx_condonacion_usuario ON agua_usuario_condonacion_luz (agua_usuario_id, estatus, anio);
