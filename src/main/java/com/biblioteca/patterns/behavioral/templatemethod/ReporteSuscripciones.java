package com.biblioteca.patterns.behavioral.templatemethod;

import java.util.List;

// Define los datos de este reporte; hereda el proceso comun de consulta y exportacion.
public final class ReporteSuscripciones extends ReporteExcel {
    @Override public String titulo() { return "Suscripciones"; }
    @Override public List<String> columnas() { return List.of("ID","Usuario","Correo","Plan","Inicio","Terminacion","Estado","Cuenta"); }
    @Override protected String consultaBase() { return "SELECT s.id,u.nombre,u.email,p.nombre,s.inicia_en,s.vence_en,CASE WHEN s.inicia_en>CURRENT_TIMESTAMP THEN 'PENDIENTE' WHEN s.vence_en<=CURRENT_TIMESTAMP THEN 'VENCIDA' ELSE 'VIGENTE' END,IF(u.activo,'ACTIVA','INACTIVA') FROM suscripciones s JOIN usuarios u ON u.id=s.usuario_id JOIN planes p ON p.codigo=s.plan_codigo"; }
    @Override protected String origen() { return "suscripciones s JOIN usuarios u ON u.id=s.usuario_id JOIN planes p ON p.codigo=s.plan_codigo"; }
    @Override protected String columnaId() { return "s.id"; }
    @Override protected String camposBusqueda() { return "CONCAT_WS(' ',u.nombre,u.email,p.nombre)"; }
}
