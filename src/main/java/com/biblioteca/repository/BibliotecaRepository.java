package com.biblioteca.repository;

import com.biblioteca.domain.Models.*;
import com.biblioteca.patterns.behavioral.state.CicloPrestamo;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class BibliotecaRepository {
    private final JdbcTemplate jdbc;

    public BibliotecaRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private static final RowMapper<Usuario> USUARIO = (r,n) -> new Usuario(r.getLong("id"),r.getString("nombre"),r.getString("email"),r.getString("password_hash"),r.getString("rol"),r.getBoolean("activo"));
    private static final RowMapper<Plan> PLAN = (r,n) -> new Plan(r.getString("codigo"),r.getString("nombre"),r.getInt("dias_prestamo"),r.getInt("max_prestamos"),r.getInt("max_reservas"),r.getBoolean("catalogo_completo"));
    private static final RowMapper<Suscripcion> SUSCRIPCION = (r,n) -> new Suscripcion(r.getLong("id"),r.getLong("usuario_id"),r.getString("plan_codigo"),r.getTimestamp("inicia_en").toLocalDateTime(),r.getTimestamp("vence_en").toLocalDateTime());
    private static final RowMapper<Libro> LIBRO = (r,n) -> new Libro(r.getLong("id"),r.getString("titulo"),r.getString("autor"),r.getString("genero"),r.getString("idioma"),r.getString("descripcion"),r.getString("isbn"),r.getString("editorial"),(Integer)r.getObject("paginas"),r.getString("acceso_minimo"),r.getInt("licencias"),r.getBoolean("activo"));
    private static final RowMapper<Archivo> ARCHIVO = (r,n) -> new Archivo(r.getLong("id"),r.getLong("libro_id"),r.getString("formato"),r.getString("clave_archivo"),r.getString("nombre_original"),r.getLong("tamano"));
    private static final RowMapper<FuenteLibro> FUENTE = (r,n) -> new FuenteLibro(r.getLong("libro_id"),r.getString("proveedor"),r.getString("identificador_externo"),r.getString("fuente_url"),r.getString("derechos"),r.getString("sha256"));
    private static final RowMapper<Prestamo> PRESTAMO = (r,n) -> new Prestamo(r.getLong("id"),r.getLong("usuario_id"),r.getLong("libro_id"),r.getTimestamp("prestado_en").toLocalDateTime(),r.getTimestamp("vence_en").toLocalDateTime(),r.getTimestamp("devuelto_en") == null ? null : r.getTimestamp("devuelto_en").toLocalDateTime());
    private static final RowMapper<Reserva> RESERVA = (r,n) -> new Reserva(r.getLong("id"),r.getLong("usuario_id"),r.getLong("libro_id"),r.getString("estado"),r.getTimestamp("creada_en").toLocalDateTime());
    private static final RowMapper<Aviso> AVISO = (r,n) -> new Aviso(r.getLong("id"),r.getString("mensaje"),r.getBoolean("leida"),r.getTimestamp("creada_en").toLocalDateTime());
    private static final RowMapper<Coleccion> COLECCION = (r,n) -> new Coleccion(r.getLong("id"),r.getString("nombre"),(Long)r.getObject("padre_id"));

    private long insert(String sql, Object... args) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i=0; i<args.length; i++) statement.setObject(i+1, args[i]);
            return statement;
        }, keys);
        return keys.getKey().longValue();
    }

    public Optional<Usuario> usuarioPorEmail(String email) {
        return jdbc.query("SELECT * FROM usuarios WHERE email=?", USUARIO, email).stream().findFirst();
    }
    public Usuario usuarioPorId(long id) {
        return jdbc.query("SELECT * FROM usuarios WHERE id=?", USUARIO, id).stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado"));
    }
    public void bloquearUsuario(long id) {
        if (jdbc.queryForList("SELECT id FROM usuarios WHERE id=? AND activo=TRUE FOR UPDATE",Long.class,id).isEmpty()) throw new IllegalArgumentException("Usuario no encontrado");
    }
    public long crearUsuario(String nombre,String email,String hash,String rol) {
        return insert("INSERT INTO usuarios(nombre,email,password_hash,rol) VALUES(?,?,?,?)", nombre,email,hash,rol);
    }
    public List<Plan> planes() { return jdbc.query("SELECT * FROM planes ORDER BY codigo", PLAN); }
    public Plan plan(String codigo) {
        return jdbc.query("SELECT * FROM planes WHERE codigo=?", PLAN, codigo).stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Plan desconocido"));
    }
    public Suscripcion suscripcion(long usuarioId) {
        return jdbc.query("SELECT * FROM suscripciones WHERE usuario_id=?", SUSCRIPCION, usuarioId).stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Suscripcion no encontrada"));
    }
    public void guardarSuscripcion(long usuarioId,String codigo,LocalDateTime inicio,LocalDateTime fin) {
        jdbc.update("INSERT INTO suscripciones(usuario_id,plan_codigo,inicia_en,vence_en) VALUES(?,?,?,?) ON DUPLICATE KEY UPDATE plan_codigo=VALUES(plan_codigo),inicia_en=VALUES(inicia_en),vence_en=VALUES(vence_en)",usuarioId,codigo,Timestamp.valueOf(inicio),Timestamp.valueOf(fin));
    }
    public List<Libro> libros(String termino,int limite,int desplazamiento) {
        return libros(termino,limite,desplazamiento,false);
    }
    public List<Libro> libros(String termino,int limite,int desplazamiento,boolean completos) {
        String q="%"+termino.trim().toLowerCase()+"%";
        return jdbc.query("SELECT * FROM libros l WHERE activo=TRUE AND (LOWER(titulo) LIKE ? OR LOWER(autor) LIKE ? OR LOWER(genero) LIKE ?) AND (?=FALSE OR (SELECT COUNT(*) FROM archivos_libro a WHERE a.libro_id=l.id AND a.formato IN ('PDF','EPUB','MOBI'))=3) ORDER BY titulo,id LIMIT ? OFFSET ?", LIBRO,q,q,q,completos,limite,desplazamiento);
    }
    public int totalLibros(String termino) {
        return totalLibros(termino,false);
    }
    public int totalLibros(String termino,boolean completos) {
        String q="%"+termino.trim().toLowerCase()+"%";
        return jdbc.queryForObject("SELECT COUNT(*) FROM libros l WHERE activo=TRUE AND (LOWER(titulo) LIKE ? OR LOWER(autor) LIKE ? OR LOWER(genero) LIKE ?) AND (?=FALSE OR (SELECT COUNT(*) FROM archivos_libro a WHERE a.libro_id=l.id AND a.formato IN ('PDF','EPUB','MOBI'))=3)",Integer.class,q,q,q,completos);
    }
    public Libro libro(long id) {
        return jdbc.query("SELECT * FROM libros WHERE id=? AND activo=TRUE", LIBRO,id).stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Libro no encontrado"));
    }
    public java.util.Map<Long,String> titulosDelUsuario(long usuarioId) {
        return jdbc.query("SELECT DISTINCT l.id,l.titulo FROM libros l WHERE EXISTS "
                + "(SELECT 1 FROM prestamos p WHERE p.libro_id=l.id AND p.usuario_id=?) OR EXISTS "
                + "(SELECT 1 FROM reservas r WHERE r.libro_id=l.id AND r.usuario_id=?)", r -> {
            java.util.Map<Long,String> titulos = new java.util.HashMap<>();
            while (r.next()) titulos.put(r.getLong("id"), r.getString("titulo"));
            return titulos;
        },usuarioId,usuarioId);
    }
    public void bloquearLibro(long id) {
        if (jdbc.queryForList("SELECT id FROM libros WHERE id=? AND activo=TRUE FOR UPDATE",Long.class,id).isEmpty()) throw new IllegalArgumentException("Libro no encontrado");
    }
    public long crearLibro(Libro b) {
        return insert("INSERT INTO libros(titulo,autor,genero,idioma,descripcion,isbn,editorial,paginas,acceso_minimo,licencias) VALUES(?,?,?,?,?,?,?,?,?,?)",b.titulo(),b.autor(),b.genero(),b.idioma(),b.descripcion(),b.isbn(),b.editorial(),b.paginas(),b.accesoMinimo(),b.licencias());
    }
    public void actualizarLibro(Libro b) {
        jdbc.update("UPDATE libros SET titulo=?,autor=?,genero=?,idioma=?,descripcion=?,isbn=?,editorial=?,paginas=?,acceso_minimo=?,licencias=? WHERE id=?",b.titulo(),b.autor(),b.genero(),b.idioma(),b.descripcion(),b.isbn(),b.editorial(),b.paginas(),b.accesoMinimo(),b.licencias(),b.id());
    }
    public void desactivarLibro(long id) { jdbc.update("UPDATE libros SET activo=FALSE WHERE id=?",id); }
    public void crearArchivo(long libroId,String formato,String clave,String nombre,long tamano) {
        jdbc.update("INSERT INTO archivos_libro(libro_id,formato,clave_archivo,nombre_original,tamano) VALUES(?,?,?,?,?)",libroId,formato,clave,nombre,tamano);
    }
    public Archivo archivo(long libroId,String formato) {
        return jdbc.query("SELECT * FROM archivos_libro WHERE libro_id=? AND formato=?",ARCHIVO,libroId,formato).stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Formato no disponible"));
    }
    public List<Archivo> archivos(long libroId) { return jdbc.query("SELECT * FROM archivos_libro WHERE libro_id=? ORDER BY formato",ARCHIVO,libroId); }
    public Optional<FuenteLibro> fuente(long libroId) {
        return jdbc.query("SELECT * FROM fuentes_libro WHERE libro_id=?",FUENTE,libroId).stream().findFirst();
    }
    public Optional<FuenteLibro> fuenteExterna(String proveedor,String identificador) {
        return jdbc.query("SELECT * FROM fuentes_libro WHERE proveedor=? AND identificador_externo=?",FUENTE,proveedor,identificador).stream().findFirst();
    }
    public void registrarFuente(FuenteLibro fuente) {
        jdbc.update("INSERT INTO fuentes_libro(libro_id,proveedor,identificador_externo,fuente_url,derechos,sha256) VALUES(?,?,?,?,?,?)",
                fuente.libroId(),fuente.proveedor(),fuente.identificadorExterno(),fuente.fuenteUrl(),fuente.derechos(),fuente.sha256());
    }
    public int prestamosActivosLibro(long libroId) { return jdbc.queryForObject("SELECT COUNT(*) FROM prestamos WHERE libro_id=? AND devuelto_en IS NULL AND vence_en>CURRENT_TIMESTAMP",Integer.class,libroId); }
    public int prestamosActivosUsuario(long usuarioId) { return jdbc.queryForObject("SELECT COUNT(*) FROM prestamos WHERE usuario_id=? AND devuelto_en IS NULL AND vence_en>CURRENT_TIMESTAMP",Integer.class,usuarioId); }
    public boolean yaPrestado(long usuarioId,long libroId) { return jdbc.queryForObject("SELECT COUNT(*) FROM prestamos WHERE usuario_id=? AND libro_id=? AND devuelto_en IS NULL AND vence_en>CURRENT_TIMESTAMP",Integer.class,usuarioId,libroId)>0; }
    public long crearPrestamo(long usuarioId,long libroId,LocalDateTime inicio,LocalDateTime fin) {
        return insert("INSERT INTO prestamos(usuario_id,libro_id,prestado_en,vence_en) VALUES(?,?,?,?)",usuarioId,libroId,Timestamp.valueOf(inicio),Timestamp.valueOf(fin));
    }
    public Prestamo prestamo(long id) {
        return jdbc.query("SELECT * FROM prestamos WHERE id=?",PRESTAMO,id).stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Prestamo no encontrado"));
    }
    public List<Prestamo> prestamosUsuario(long userId) { return jdbc.query("SELECT * FROM prestamos WHERE usuario_id=? ORDER BY prestado_en DESC LIMIT 100",PRESTAMO,userId); }
    public void devolver(long id) { jdbc.update("UPDATE prestamos SET devuelto_en=? WHERE id=? AND devuelto_en IS NULL",Timestamp.valueOf(LocalDateTime.now()),id); }
    public boolean tienePrestamo(long userId,long bookId) {
        return jdbc.query("SELECT * FROM prestamos WHERE usuario_id=? AND libro_id=? ORDER BY id DESC LIMIT 1",PRESTAMO,userId,bookId)
                .stream().anyMatch(p -> new CicloPrestamo(p,LocalDateTime.now()).permiteLectura());
    }
    public List<Prestamo> vencidosPendientes(int limite) {
        return jdbc.query("SELECT * FROM prestamos WHERE vencimiento_procesado=FALSE AND devuelto_en IS NULL AND vence_en<=CURRENT_TIMESTAMP ORDER BY vence_en,id LIMIT ?",PRESTAMO,limite);
    }
    public void bloquearCirculacionHistorica(long usuarioId,long libroId) {
        jdbc.queryForList("SELECT id FROM usuarios WHERE id=? FOR UPDATE",Long.class,usuarioId);
        jdbc.queryForList("SELECT id FROM libros WHERE id=? FOR UPDATE",Long.class,libroId);
    }
    public boolean marcarVencimiento(long id) {
        return jdbc.update("UPDATE prestamos SET vencimiento_procesado=TRUE WHERE id=? AND vencimiento_procesado=FALSE AND devuelto_en IS NULL AND vence_en<=CURRENT_TIMESTAMP",id)==1;
    }
    public boolean libroActivo(long id) { return jdbc.queryForObject("SELECT COUNT(*) FROM libros WHERE id=? AND activo=TRUE",Integer.class,id)>0; }
    public List<Libro> librosActivos() { return jdbc.query("SELECT * FROM libros WHERE activo=TRUE ORDER BY titulo,id",LIBRO); }
    public List<Archivo> archivosCatalogo() { return jdbc.query("SELECT a.* FROM archivos_libro a JOIN libros l ON l.id=a.libro_id WHERE l.activo=TRUE",ARCHIVO); }
    public record Asignacion(long coleccionId,long libroId) {}
    public List<Asignacion> asignaciones() {
        return jdbc.query("SELECT coleccion_id,libro_id FROM coleccion_libros ORDER BY coleccion_id,libro_id",(r,n)->new Asignacion(r.getLong(1),r.getLong(2)));
    }
    public int reservasPendientesUsuario(long id) { return jdbc.queryForObject("SELECT COUNT(*) FROM reservas WHERE usuario_id=? AND estado='PENDIENTE'",Integer.class,id); }
    public boolean yaReservado(long userId,long bookId) { return jdbc.queryForObject("SELECT COUNT(*) FROM reservas WHERE usuario_id=? AND libro_id=? AND estado='PENDIENTE'",Integer.class,userId,bookId)>0; }
    public long crearReserva(long userId,long bookId) { return insert("INSERT INTO reservas(usuario_id,libro_id,creada_en) VALUES(?,?,?)",userId,bookId,Timestamp.valueOf(LocalDateTime.now())); }
    public List<Reserva> reservasUsuario(long userId) { return jdbc.query("SELECT * FROM reservas WHERE usuario_id=? ORDER BY creada_en DESC LIMIT 100",RESERVA,userId); }
    public Optional<Reserva> primeraReserva(long bookId) { return jdbc.query("SELECT * FROM reservas WHERE libro_id=? AND estado='PENDIENTE' ORDER BY creada_en,id LIMIT 1",RESERVA,bookId).stream().findFirst(); }
    public void cambiarReserva(long id,String estado) { jdbc.update("UPDATE reservas SET estado=? WHERE id=?",estado,id); }
    public void cancelarReserva(long id,long userId) { jdbc.update("UPDATE reservas SET estado='CANCELADA' WHERE id=? AND usuario_id=? AND estado='PENDIENTE'",id,userId); }
    public void notificar(long userId,String mensaje) { jdbc.update("INSERT INTO notificaciones(usuario_id,mensaje,creada_en) VALUES(?,?,?)",userId,mensaje,Timestamp.valueOf(LocalDateTime.now())); }
    public List<Aviso> notificaciones(long userId) { return jdbc.query("SELECT * FROM notificaciones WHERE usuario_id=? ORDER BY creada_en DESC LIMIT 50",AVISO,userId); }
    public void marcarLeida(long id,long userId) { jdbc.update("UPDATE notificaciones SET leida=TRUE WHERE id=? AND usuario_id=?",id,userId); }
    public void guardarBusqueda(long userId,String termino) { jdbc.update("INSERT INTO busquedas(usuario_id,termino,creada_en) VALUES(?,?,?)",userId,termino,Timestamp.valueOf(LocalDateTime.now())); }
    public Optional<String> preferencia(long userId) { return jdbc.queryForList("SELECT genero FROM preferencias WHERE usuario_id=?",String.class,userId).stream().findFirst(); }
    public void guardarPreferencia(long userId,String genero) { jdbc.update("INSERT INTO preferencias(usuario_id,genero) VALUES(?,?) ON DUPLICATE KEY UPDATE genero=VALUES(genero)",userId,genero); }
    public void valorar(long userId,long bookId,int puntos) { jdbc.update("INSERT INTO valoraciones(usuario_id,libro_id,puntos,creada_en) VALUES(?,?,?,?) ON DUPLICATE KEY UPDATE puntos=VALUES(puntos),creada_en=VALUES(creada_en)",userId,bookId,puntos,Timestamp.valueOf(LocalDateTime.now())); }
    public Optional<String> generoFavorito(long userId) { return jdbc.queryForList("SELECT l.genero FROM libros l JOIN prestamos p ON p.libro_id=l.id WHERE p.usuario_id=? GROUP BY l.genero ORDER BY COUNT(*) DESC LIMIT 1",String.class,userId).stream().findFirst(); }
    public Optional<String> generoMejorValorado(long userId) { return jdbc.queryForList("SELECT l.genero FROM libros l JOIN valoraciones v ON v.libro_id=l.id WHERE v.usuario_id=? GROUP BY l.genero ORDER BY SUM(v.puntos) DESC LIMIT 1",String.class,userId).stream().findFirst(); }
    public Optional<String> ultimaBusqueda(long userId) { return jdbc.queryForList("SELECT termino FROM busquedas WHERE usuario_id=? ORDER BY creada_en DESC LIMIT 1",String.class,userId).stream().findFirst(); }
    public void guardarRecomendaciones(long userId,List<Libro> libros) {
        // Conserva el ultimo resultado realmente calculado para cada usuario; no inventa recomendaciones.
        List<Long> anteriores=jdbc.queryForList("SELECT libro_id FROM recomendaciones_usuario WHERE usuario_id=? ORDER BY posicion",Long.class,userId);
        if (anteriores.equals(libros.stream().map(Libro::id).toList())) return;
        jdbc.update("DELETE FROM recomendaciones_usuario WHERE usuario_id=?",userId);
        LocalDateTime fecha=LocalDateTime.now();
        for (int i=0;i<libros.size();i++) jdbc.update("INSERT INTO recomendaciones_usuario(usuario_id,libro_id,posicion,generada_en) VALUES(?,?,?,?)",userId,libros.get(i).id(),i+1,Timestamp.valueOf(fecha));
    }
    public List<Libro> recomendar(long userId,String genero,String termino,boolean completo) {
        String patron="%"+termino.toLowerCase(java.util.Locale.ROOT)+"%";
        return jdbc.query(BASE_RECOMENDACIONES+" ORDER BY (CASE WHEN l.genero=? THEN 4 ELSE 0 END + CASE WHEN ?<>'' AND (LOWER(l.titulo) LIKE ? OR LOWER(l.autor) LIKE ?) THEN 2 ELSE 0 END + COALESCE((SELECT AVG(v.puntos) FROM valoraciones v WHERE v.libro_id=l.id),0)) DESC,l.creado_en DESC,l.id DESC LIMIT 12",LIBRO,completo,userId,genero,termino,patron,patron);
    }
    private static final String BASE_RECOMENDACIONES="SELECT l.* FROM libros l WHERE l.activo=TRUE AND (? OR l.acceso_minimo='BASICO') AND NOT EXISTS (SELECT 1 FROM prestamos p WHERE p.usuario_id=? AND p.libro_id=l.id)";
    public List<Libro> recomendarMejorValorados(long userId,boolean completo) {
        // Las dos estrategias comparten las restricciones de acceso y exclusion de libros ya prestados.
        return jdbc.query(BASE_RECOMENDACIONES+" ORDER BY COALESCE((SELECT AVG(v.puntos) FROM valoraciones v WHERE v.libro_id=l.id),0) DESC,(SELECT COUNT(*) FROM valoraciones v WHERE v.libro_id=l.id) DESC,l.creado_en DESC,l.id DESC LIMIT 12",LIBRO,completo,userId);
    }
    public List<Coleccion> colecciones() { return jdbc.query("SELECT * FROM colecciones ORDER BY nombre",COLECCION); }
    public long crearColeccion(String nombre,Long padreId) { return insert("INSERT INTO colecciones(nombre,padre_id) VALUES(?,?)",nombre,padreId); }
    public void agregarColeccionLibro(long collectionId,long bookId) { jdbc.update("INSERT IGNORE INTO coleccion_libros(coleccion_id,libro_id) VALUES(?,?)",collectionId,bookId); }
    public void auditar(Long userId,String accion,String entidad,Long entityId) {
        if(userId==null) {
            var auth=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            if(auth!=null && auth.isAuthenticated() && !(auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken))
                userId=usuarioPorEmail(auth.getName()).map(Usuario::id).orElse(null);
        }
        jdbc.update("INSERT INTO auditoria(usuario_id,accion,entidad,entidad_id,fecha) VALUES(?,?,?,?,?)",userId,accion,entidad,entityId,Timestamp.valueOf(LocalDateTime.now())); }
}
