package com.biblioteca.patterns.behavioral.templatemethod;

import java.util.List;

// Define los datos de este reporte; hereda el proceso comun de consulta y exportacion.
public final class ReporteReservas extends ReporteExcel {
    @Override public String titulo() { return "Reservas"; }
    @Override public List<String> columnas() { return List.of("ID","Usuario","Correo","Libro","Creada","Estado"); }
    @Override protected String consultaBase() { return "SELECT r.id,u.nombre,u.email,l.titulo,r.creada_en,r.estado FROM reservas r JOIN usuarios u ON u.id=r.usuario_id JOIN libros l ON l.id=r.libro_id"; }
    @Override protected String origen() { return "reservas r JOIN usuarios u ON u.id=r.usuario_id JOIN libros l ON l.id=r.libro_id"; }
    @Override protected String columnaId() { return "r.id"; }
    @Override protected String camposBusqueda() { return "CONCAT_WS(' ',u.nombre,u.email,l.titulo)"; }
}
