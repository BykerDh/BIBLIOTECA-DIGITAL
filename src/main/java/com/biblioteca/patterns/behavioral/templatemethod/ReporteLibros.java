package com.biblioteca.patterns.behavioral.templatemethod;

import java.util.List;

// Define los datos de este reporte; hereda el proceso comun de consulta y exportacion.
public final class ReporteLibros extends ReporteExcel {
    @Override public String titulo() { return "Libros"; }
    @Override public List<String> columnas() { return List.of("ID","Titulo","Autor","Genero","Idioma","Plan minimo","Licencias","Formatos","Estado"); }
    @Override protected String consultaBase() { return "SELECT l.id,l.titulo,l.autor,l.genero,l.idioma,l.acceso_minimo,l.licencias,COALESCE((SELECT GROUP_CONCAT(a.formato ORDER BY a.formato SEPARATOR ', ') FROM archivos_libro a WHERE a.libro_id=l.id),'Sin archivos'),IF(l.activo,'ACTIVO','RETIRADO') FROM libros l"; }
    @Override protected String origen() { return "libros l"; }
    @Override protected String columnaId() { return "l.id"; }
    @Override protected String camposBusqueda() { return "CONCAT_WS(' ',l.titulo,l.autor,l.genero)"; }
}
