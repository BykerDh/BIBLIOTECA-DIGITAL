package com.biblioteca.patterns.behavioral.observer;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AuditoriaGobierno implements ObservadorGobierno {
    private final JdbcTemplate jdbc;
    public AuditoriaGobierno(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    @Override public void actualizar(EventoGobierno e) {
        jdbc.update("INSERT INTO auditoria(usuario_id,accion,entidad,entidad_id,fecha,detalle) VALUES(?,?,?,?,CURRENT_TIMESTAMP,?)",
                e.actorId(),e.accion(),e.entidad(),e.referenciaId(),e.detalle());
    }
}
