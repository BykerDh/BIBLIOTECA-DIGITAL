-- Las sesiones deben admitir la misma longitud de correo que la tabla usuarios.
ALTER TABLE SPRING_SESSION MODIFY COLUMN PRINCIPAL_NAME VARCHAR(190);
