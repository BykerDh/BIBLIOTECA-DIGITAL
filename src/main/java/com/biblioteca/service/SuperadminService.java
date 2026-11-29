package com.biblioteca.service;

import com.biblioteca.repository.BibliotecaRepository;
import com.biblioteca.security.AccesoActual;
import com.biblioteca.patterns.behavioral.observer.*;
import com.biblioteca.patterns.behavioral.templatemethod.ReporteAuditoria;
import com.biblioteca.patterns.behavioral.templatemethod.ReporteExcel.Pagina;
import java.io.*;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@PreAuthorize("hasRole('SUPERADMIN')")
@Transactional(readOnly=true)
public class SuperadminService {
    private final JdbcTemplate jdbc;
    private final BibliotecaRepository repo;
    private final AccesoActual acceso;
    private final PublicadorGobierno eventos;
    private final ReporteAuditoria auditoria=new ReporteAuditoria();
    public SuperadminService(JdbcTemplate jdbc,BibliotecaRepository repo,AccesoActual acceso,PublicadorGobierno eventos) {
        this.jdbc=jdbc;this.repo=repo;this.acceso=acceso;this.eventos=eventos;
    }
    public record Cuenta(long id,String nombre,String email,String rol,boolean activo,long version,LocalDateTime creadoEn) {}
    public record Cuentas(List<Cuenta> filas,long total,int pagina,int tamano) {}
    public record Politica(String codigo,String nombre,int dias,int prestamos,int reservas,long version) {}
    public record Resumen(long cuentas,long administradores,long suspendidas,long libros) {}
    public Resumen resumen() {
        return new Resumen(contar("SELECT COUNT(*) FROM usuarios"),contar("SELECT COUNT(*) FROM usuarios WHERE rol='ADMIN' AND activo=TRUE"),
                contar("SELECT COUNT(*) FROM usuarios WHERE activo=FALSE"),contar("SELECT COUNT(*) FROM libros WHERE activo=TRUE"));
    }
    private long contar(String sql) { return jdbc.queryForObject(sql,Long.class); }
    public Cuentas cuentas(String q,int pagina) {
        if(q==null || q.length()>200)throw new IllegalArgumentException("La busqueda debe tener hasta 200 caracteres");
        String patron="%"+q.trim()+"%";
        String filtro=" FROM usuarios WHERE CONCAT_WS(' ',nombre,email,rol) LIKE ?";
        long total=jdbc.queryForObject("SELECT COUNT(*)"+filtro,Long.class,patron);
        int p=(int)Math.min(Math.max(0,pagina),Math.max(0,(total-1)/20));
        var filas=jdbc.query("SELECT id,nombre,email,rol,activo,version_seguridad,creado_en"+filtro+" ORDER BY id DESC LIMIT 20 OFFSET ?",
                (r,n)->new Cuenta(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getBoolean(5),r.getLong(6),r.getTimestamp(7).toLocalDateTime()),patron,(long)p*20);
        return new Cuentas(filas,total,p,20);
    }
    private String motivo(String motivo) {
        if(motivo==null || motivo.trim().length()<5 || motivo.trim().length()>300)
            throw new IllegalArgumentException("Escribe un motivo entre 5 y 300 caracteres");
        return motivo.trim();
    }
    @Transactional public void cambiarRol(long id,String rol,long version,String razon) {
        String motivo=motivo(razon);
        if(!List.of("ADMIN","USER").contains(rol))throw new IllegalArgumentException("Solo se puede asignar Usuario o Administrador");
        long actor=acceso.superadministrador().id();
        var cuenta=cuentaBloqueada(id);
        if(id==actor || cuenta.rol().equals("SUPERADMIN"))throw new IllegalArgumentException("La unica cuenta de superadministracion esta protegida");
        if(!cuenta.activo())throw new IllegalStateException("Reactiva la cuenta antes de cambiar su rol");
        if(cuenta.rol().equals(rol))throw new IllegalArgumentException("La cuenta ya tiene ese rol");
        int n=jdbc.update("UPDATE usuarios SET rol=?,version_seguridad=version_seguridad+1 WHERE id=? AND version_seguridad=?",rol,id,version);
        comprobarVersion(n);revocar(cuenta.email());
        eventos.publicar(new EventoGobierno(actor,id,"CAMBIAR_ROL","USUARIO",id,cuenta.rol()+" → "+rol+". Motivo: "+motivo));
    }
    @Transactional public void cambiarEstado(long id,boolean activo,long version,String razon) {
        String motivo=motivo(razon);long actor=acceso.superadministrador().id();
        var cuenta=cuentaBloqueada(id);
        if(id==actor || cuenta.rol().equals("SUPERADMIN"))throw new IllegalArgumentException("La unica cuenta de superadministracion esta protegida");
        if(cuenta.activo()==activo)throw new IllegalArgumentException("La cuenta ya tiene ese estado");
        int n=jdbc.update("UPDATE usuarios SET activo=?,version_seguridad=version_seguridad+1 WHERE id=? AND version_seguridad=?",activo,id,version);
        comprobarVersion(n);revocar(cuenta.email());
        eventos.publicar(new EventoGobierno(actor,id,activo?"REACTIVAR_CUENTA":"SUSPENDER_CUENTA","USUARIO",id,
                (activo?"Cuenta reactivada":"Cuenta suspendida")+". Motivo: "+motivo));
    }
    private void revocar(String email) { jdbc.update("DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME=?",email); }
    private com.biblioteca.domain.Models.Usuario cuentaBloqueada(long id) {
        return jdbc.query("SELECT id,nombre,email,rol,activo FROM usuarios WHERE id=? FOR UPDATE",
                (r,n)->new com.biblioteca.domain.Models.Usuario(r.getLong(1),r.getString(2),r.getString(3),"",r.getString(4),r.getBoolean(5)),id)
                .stream().findFirst().orElseThrow(()->new IllegalArgumentException("Cuenta no encontrada"));
    }
    private void comprobarVersion(int n) { if(n!=1)throw new IllegalStateException("Los datos cambiaron. Recarga la pagina antes de guardar"); }
    public List<Politica> politicas() {
        return jdbc.query("SELECT codigo,nombre,dias_prestamo,max_prestamos,max_reservas,version FROM planes ORDER BY codigo",
                (r,n)->new Politica(r.getString(1),r.getString(2),r.getInt(3),r.getInt(4),r.getInt(5),r.getLong(6)));
    }
    @Transactional public void cambiarPolitica(String codigo,int dias,int prestamos,int reservas,long version,String razon) {
        String motivo=motivo(razon);long actor=acceso.superadministrador().id();
        if(!List.of("BASICO","PREMIUM").contains(codigo) || dias<1 || dias>365 || prestamos<1 || prestamos>100 || reservas<1 || reservas>100)
            throw new IllegalArgumentException("Usa de 1 a 365 dias y de 1 a 100 prestamos y reservas");
        jdbc.queryForList("SELECT codigo FROM planes WHERE codigo=? FOR UPDATE",codigo);var anterior=repo.plan(codigo);
        int n=jdbc.update("UPDATE planes SET dias_prestamo=?,max_prestamos=?,max_reservas=?,version=version+1 WHERE codigo=? AND version=?",
                dias,prestamos,reservas,codigo,version);comprobarVersion(n);
        eventos.publicar(new EventoGobierno(actor,null,"CAMBIAR_POLITICA","PLAN",0,codigo+": dias "+anterior.diasPrestamo()+" → "+dias+
                "; prestamos "+anterior.maxPrestamos()+" → "+prestamos+"; reservas "+anterior.maxReservas()+" → "+reservas+". Motivo: "+motivo));
    }
    public Pagina auditoria(String q,int pagina) { return auditoria.consultar(jdbc,q,pagina); }
    public List<String> columnasAuditoria() { return auditoria.columnas(); }
    public void exportarAuditoria(String q,OutputStream salida) throws IOException { auditoria.exportar(jdbc,q,salida); }
}
