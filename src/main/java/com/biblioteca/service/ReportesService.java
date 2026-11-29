package com.biblioteca.service;

import com.biblioteca.patterns.behavioral.templatemethod.*;
import com.biblioteca.patterns.behavioral.templatemethod.ReporteExcel.Pagina;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportesService {
    public enum Seccion {
        LIBROS(new ReporteLibros()),
        PRESTAMOS(new ReportePrestamos()),
        RESERVAS(new ReporteReservas()),
        RECOMENDACIONES(new ReporteRecomendaciones()),
        SUSCRIPCIONES(new ReporteSuscripciones());
        // Plantillas sin estado mutable: una peticion no comparte hojas ni filas con otra.
        private final ReporteExcel plantilla;
        Seccion(ReporteExcel plantilla) { this.plantilla=plantilla; }
        public String titulo() { return plantilla.titulo(); }
        public String ruta() { return name().toLowerCase(Locale.ROOT); }
        public List<String> columnas() { return plantilla.columnas(); }
        public static Seccion de(String ruta) {
            try { return valueOf(ruta.toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException error) { throw new IllegalArgumentException("Reporte desconocido"); }
        }
    }
    private final JdbcTemplate jdbc;
    public ReportesService(JdbcTemplate jdbc) { this.jdbc=jdbc; }

    @Transactional(readOnly=true)
    public Pagina consultar(Seccion seccion,String q,int pagina) {
        return seccion.plantilla.consultar(jdbc,q,pagina);
    }
    @Transactional(readOnly=true)
    public void exportar(Seccion seccion,String q,OutputStream salida) throws IOException {
        seccion.plantilla.exportar(jdbc,q,salida);
    }
}
