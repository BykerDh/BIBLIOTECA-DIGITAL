package com.biblioteca.patterns.behavioral.templatemethod;

import java.util.List;

// Define los datos de este reporte; hereda el proceso comun de consulta y exportacion.
public final class ReporteRecomendaciones extends ReporteExcel {
    @Override public String titulo() { return "Recomendaciones"; }
    @Override public List<String> columnas() { return List.of("ID","Usuario","Correo","Libro recomendado","Posicion","Generada"); }
    @Override protected String consultaBase() { return "SELECT r.id,u.nombre,u.email,l.titulo,r.posicion,r.generada_en FROM recomendaciones_usuario r JOIN usuarios u ON u.id=r.usuario_id JOIN libros l ON l.id=r.libro_id"; }
    @Override protected String origen() { return "recomendaciones_usuario r JOIN usuarios u ON u.id=r.usuario_id JOIN libros l ON l.id=r.libro_id"; }
    @Override protected String columnaId() { return "r.id"; }
    @Override protected String camposBusqueda() { return "CONCAT_WS(' ',u.nombre,u.email,l.titulo)"; }
}
