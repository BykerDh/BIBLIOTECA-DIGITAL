ALTER TABLE usuarios
  ADD COLUMN version_seguridad BIGINT NOT NULL DEFAULT 0,
  ADD COLUMN superadministrador_unico TINYINT GENERATED ALWAYS AS
    (CASE WHEN rol = 'SUPERADMIN' THEN 1 ELSE NULL END) STORED,
  ADD UNIQUE KEY uq_superadministrador_unico (superadministrador_unico);

ALTER TABLE planes ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE auditoria ADD COLUMN detalle VARCHAR(1000) NULL;
CREATE INDEX ix_usuarios_rol_activo ON usuarios (rol,activo);
