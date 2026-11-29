package com.biblioteca.patterns.behavioral.templatemethod;

import java.util.List;

// Define los datos de este reporte; hereda el proceso comun de consulta y exportacion.
public final class ReportePrestamos extends ReporteExcel {
    @Override public String titulo() { return "Prestamos"; }
    @Override public List<String> columnas() { return List.of("ID","Usuario","Correo","Libro","Inicio","Vencimiento","Devolucion","Estado"); }
    @Override protected String consultaBase() { return "SELECT p.id,u.nombre,u.email,l.titulo,p.prestado_en,p.vence_en,p.devuelto_en,CASE WHEN p.devuelto_en IS NOT NULL THEN 'DEVUELTO' WHEN p.vence_en<=CURRENT_TIMESTAMP THEN 'VENCIDO' ELSE 'VIGENTE' END FROM prestamos p JOIN usuarios u ON u.id=p.usuario_id JOIN libros l ON l.id=p.libro_id"; }
    @Override protected String origen() { return "prestamos p JOIN usuarios u ON u.id=p.usuario_id JOIN libros l ON l.id=p.libro_id"; }
    @Override protected String columnaId() { return "p.id"; }
    @Override protected String camposBusqueda() { return "CONCAT_WS(' ',u.nombre,u.email,l.titulo)"; }
}
