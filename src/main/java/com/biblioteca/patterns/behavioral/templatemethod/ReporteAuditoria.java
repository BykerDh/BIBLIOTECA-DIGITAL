package com.biblioteca.patterns.behavioral.templatemethod;

import java.util.List;

public final class ReporteAuditoria extends ReporteExcel {
    @Override public String titulo() { return "Auditoria"; }
    @Override public List<String> columnas() { return List.of("ID","Fecha","Responsable","Correo","Accion","Entidad","Referencia","Detalle"); }
    @Override protected String origen() { return "auditoria a LEFT JOIN usuarios u ON u.id=a.usuario_id"; }
    @Override protected String consultaBase() { return "SELECT a.id,a.fecha,COALESCE(u.nombre,'Sistema / registro anterior'),COALESCE(u.email,''),a.accion,a.entidad,a.entidad_id,COALESCE(a.detalle,'') FROM "+origen(); }
    @Override protected String columnaId() { return "a.id"; }
    @Override protected String camposBusqueda() { return "CONCAT_WS(' ',u.nombre,u.email,a.accion,a.entidad,a.detalle)"; }
}
