package com.biblioteca.patterns.behavioral.templatemethod;

import java.io.IOException;
import java.io.OutputStream;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.jdbc.core.JdbcTemplate;

// Template Method fija el orden: validar filtro, preparar hojas, leer lotes y escribir el Excel.
// Las subclases aportan consultas y columnas; no pueden reemplazar los metodos finales.
public abstract class ReporteExcel {
    public abstract String titulo();
    public abstract List<String> columnas();
    protected abstract String consultaBase();
    protected abstract String origen();
    protected abstract String columnaId();
    protected abstract String camposBusqueda();

    public record Fila(long id,List<Object> valores) {
        public List<String> texto() {
            return valores.stream().map(v-> v==null ? "—" : v instanceof Timestamp t
                    ? t.toLocalDateTime().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) : v.toString()).toList();
        }
    }
    public record Pagina(List<Fila> filas,long total,int pagina,int tamano) {}
    private String filtro(String q) {
        if(q==null || q.length()>200) throw new IllegalArgumentException("La busqueda debe tener hasta 200 caracteres");
        return "%"+q.trim()+"%";
    }
    private Fila fila(ResultSet r,int n) throws SQLException {
        var valores=new ArrayList<Object>();
        for(int i=1;i<=r.getMetaData().getColumnCount();i++) valores.add(r.getObject(i));
        return new Fila(r.getLong(1),Collections.unmodifiableList(valores));
    }
    public final Pagina consultar(JdbcTemplate jdbc,String q,int pagina) {
        String patron=filtro(q);
        long total=jdbc.queryForObject("SELECT COUNT(*) FROM "+origen()+" WHERE "+camposBusqueda()+" LIKE ?",Long.class,patron);
        int p=(int)Math.min(Math.max(0,pagina),Math.max(0,(total-1)/50));
        var filas=jdbc.query(consultaBase()+" WHERE "+camposBusqueda()+" LIKE ? ORDER BY "+columnaId()+" LIMIT 50 OFFSET ?",this::fila,patron,(long)p*50);
        return new Pagina(filas,total,p,50);
    }
    public final void exportar(JdbcTemplate jdbc,String q,OutputStream salida) throws IOException {
        String patron=filtro(q);
        // Paginacion por ID y ventana de 100 filas: el reporte completo no se carga en memoria.
        try(var libro=new SXSSFWorkbook(100)) {
            libro.setCompressTempFiles(true);
            CellStyle cabecera=libro.createCellStyle();Font fuente=libro.createFont();fuente.setBold(true);fuente.setColor(IndexedColors.WHITE.getIndex());cabecera.setFont(fuente);
            cabecera.setFillForegroundColor(IndexedColors.TEAL.getIndex());cabecera.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            CellStyle fecha=libro.createCellStyle();fecha.setDataFormat(libro.createDataFormat().getFormat("dd/mm/yyyy hh:mm"));
            int numeroHoja=1,fila=0;Sheet hoja=hoja(libro,numeroHoja,cabecera);long ultimo=0;
            while(true) {
                var lote=jdbc.query(consultaBase()+" WHERE "+camposBusqueda()+" LIKE ? AND "+columnaId()+">? ORDER BY "+columnaId()+" LIMIT 500",this::fila,patron,ultimo);
                if(lote.isEmpty()) break;
                for(Fila registro:lote) {
                    if(fila>=1_048_573) { hoja.setAutoFilter(new CellRangeAddress(1,fila+1,0,columnas().size()-1));hoja=hoja(libro,++numeroHoja,cabecera);fila=0; }
                    Row row=hoja.createRow(++fila+1);
                    for(int i=0;i<registro.valores.size();i++) {
                        Cell cell=row.createCell(i);Object valor=registro.valores.get(i);
                        if(valor instanceof Timestamp t) { cell.setCellValue(t.toLocalDateTime());cell.setCellStyle(fecha); }
                        else if(valor instanceof Number n && i!=0) cell.setCellValue(n.doubleValue());
                        else if(valor!=null) cell.setCellValue(valor.toString()); // Texto, nunca formulas procedentes de usuarios.
                    }
                    ultimo=registro.id;
                }
            }
            hoja.setAutoFilter(new CellRangeAddress(1,Math.max(1,fila+1),0,columnas().size()-1));
            libro.write(salida);
        }
    }
    private Sheet hoja(SXSSFWorkbook libro,int numero,CellStyle cabecera) {
        Sheet hoja=libro.createSheet(titulo()+(numero==1?"":" "+numero));
        hoja.createRow(0).createCell(0).setCellValue("Biblioteca UTS · "+titulo()+" · "+LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
        Row encabezado=hoja.createRow(1);encabezado.setHeightInPoints(25);
        for(int i=0;i<columnas().size();i++) { Cell c=encabezado.createCell(i);c.setCellValue(columnas().get(i));c.setCellStyle(cabecera);hoja.setColumnWidth(i,(i==0?12:32)*256); }
        hoja.createFreezePane(0,2);hoja.setRepeatingRows(new CellRangeAddress(0,1,-1,-1));
        return hoja;
    }
}
