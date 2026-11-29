package com.biblioteca.service;

import com.biblioteca.domain.Models.*;
import com.biblioteca.patterns.behavioral.iterator.RecorridoColeccion;
import com.biblioteca.patterns.behavioral.memento.FichaEditable;
import com.biblioteca.patterns.behavioral.memento.HistorialFicha;
import com.biblioteca.patterns.behavioral.visitor.InformeCatalogoVisitor;
import com.biblioteca.patterns.creational.builder.FichaLibro;
import com.biblioteca.patterns.creational.prototype.PlantillaLibroDigital;
import com.biblioteca.patterns.creational.singleton.ConfiguracionBiblioteca;
import com.biblioteca.patterns.structural.adapter.ArchivoResourceAdapter;
import com.biblioteca.patterns.structural.adapter.ContenidoLibro;
import com.biblioteca.patterns.structural.composite.ComponenteCatalogo.ColeccionNodo;
import com.biblioteca.patterns.structural.composite.ComponenteCatalogo.LibroHoja;
import com.biblioteca.repository.BibliotecaRepository;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipFile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class CatalogoService {
    private final BibliotecaRepository repo;
    private final Path storage;
    private final HistorialFicha historial;
    public CatalogoService(BibliotecaRepository repo,@Value("${app.storage.path}") String storageDir,HistorialFicha historial) throws IOException {
        this.repo=repo;
        this.historial=historial;
        this.storage=Path.of(storageDir).toAbsolutePath().normalize();
        Files.createDirectories(storage);
    }
    public List<Libro> buscar(String texto,int pagina) { return repo.libros(texto,20,Math.max(0,pagina)*20); }
    public int total(String texto) { return repo.totalLibros(texto); }
    public List<Libro> buscar(String texto,int pagina,boolean completos) { return repo.libros(texto,20,Math.max(0,pagina)*20,completos); }
    public int total(String texto,boolean completos) { return repo.totalLibros(texto,completos); }
    public Libro libro(long id) { return repo.libro(id); }
    public List<Archivo> archivos(long id) { return repo.archivos(id); }
    public List<Coleccion> colecciones() { return repo.colecciones(); }

    public record PaginaColeccion(String nombre,List<LibroHoja> libros,int pagina,int total) {}

    public PaginaColeccion librosColeccion(long id,int pagina) {
        Coleccion coleccion=repo.colecciones().stream().filter(c -> c.id()==id).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Coleccion no encontrada"));
        // Se selecciona el nodo del arbol completo; Iterator oculta la profundidad al cliente.
        var raices=arbolColecciones();
        var pendientes=new java.util.ArrayDeque<ColeccionNodo>(raices);
        ColeccionNodo seleccionada=null;
        var visitadas=new java.util.HashSet<Long>();
        while (!pendientes.isEmpty()) {
            var nodo=pendientes.removeFirst();
            if (!visitadas.add(nodo.id())) continue;
            if (nodo.id()==id) { seleccionada=nodo; break; }
            for (var hijo:nodo.hijos()) if (hijo instanceof ColeccionNodo c) pendientes.add(c);
        }
        if (seleccionada==null) throw new IllegalStateException("Coleccion fuera del arbol");
        int p=Math.max(0,pagina),total=0;
        List<LibroHoja> resultado=new ArrayList<>();
        long inicio=(long)p*20;
        for (LibroHoja libro:new RecorridoColeccion(List.of(seleccionada))) {
            if (total>=inicio && resultado.size()<20) resultado.add(libro);
            total++;
        }
        return new PaginaColeccion(coleccion.nombre(),List.copyOf(resultado),p,total);
    }

    public long versionFicha(long id) { return historial.version(id); }
    public List<HistorialFicha.Entrada> historial(long id) { return historial.entradas(id); }

    @Transactional(readOnly=true)
    public Map<String,Object> datosEdicion(long id) {
        // Lee ficha y version en la misma instantanea de la base de datos.
        return Map.of("libro",repo.libro(id),"version",historial.version(id),
                "historial",historial.entradas(id),"archivos",repo.archivos(id));
    }

    @Transactional
    public long crear(String titulo,String autor,String genero,String idioma,String descripcion,String isbn,
                      String editorial,Integer paginas,String acceso,int licencias) {
        Libro ficha=new FichaLibro.Builder(titulo,autor).conGenero(genero).conIdioma(idioma)
                .conDescripcion(descripcion).conIsbn(isbn).conEditorial(editorial)
                .conPaginas(paginas).conAccesoMinimo(acceso).conLicencias(licencias).construir();
        long id=repo.crearLibro(ficha);
        repo.auditar(null,"CREAR_LIBRO","LIBRO",id);
        return id;
    }
    @Transactional
    public void actualizar(long id,long version,String titulo,String autor,String genero,String idioma,String descripcion,
                           String isbn,String editorial,Integer paginas,String acceso,int licencias) {
        repo.bloquearLibro(id);
        historial.comprobarVersion(id,version);
        Libro anterior=repo.libro(id);
        if (licencias<repo.prestamosActivosLibro(id)) throw new IllegalStateException("No puedes reducir las licencias por debajo de los prestamos activos");
        Libro ficha=new FichaLibro.Builder(titulo,autor).conGenero(genero).conIdioma(idioma)
                .conDescripcion(descripcion).conIsbn(isbn).conEditorial(editorial)
                .conPaginas(paginas).conAccesoMinimo(acceso).conLicencias(licencias).construir();
        // Solo los cambios descriptivos generan un punto de deshacer.
        var nuevoEstado=new Libro(id,ficha.titulo(),ficha.autor(),ficha.genero(),ficha.idioma(),ficha.descripcion(),
                ficha.isbn(),ficha.editorial(),ficha.paginas(),ficha.accesoMinimo(),ficha.licencias(),true);
        var recuerdo=new FichaEditable(anterior).guardar();
        if (!recuerdo.equals(new FichaEditable(nuevoEstado).guardar())) historial.guardar(recuerdo);
        repo.actualizarLibro(nuevoEstado);
        historial.avanzarVersion(id);
        repo.auditar(null,"ACTUALIZAR_LIBRO","LIBRO",id);
    }
    @Transactional
    public void deshacer(long id,long version) {
        repo.bloquearLibro(id);
        historial.comprobarVersion(id,version);
        FichaEditable ficha=new FichaEditable(repo.libro(id));
        ficha.restaurar(historial.extraerUltimo(id));
        repo.actualizarLibro(ficha.estado());
        historial.avanzarVersion(id);
        repo.auditar(null,"DESHACER_FICHA","LIBRO",id);
    }
    @Transactional
    public long clonar(long id,String nuevoTitulo) {
        if (nuevoTitulo==null || nuevoTitulo.isBlank()) throw new IllegalArgumentException("Indica el titulo de la copia");
        Libro copia=new PlantillaLibroDigital(repo.libro(id)).clonar(nuevoTitulo.trim());
        long nuevoId=repo.crearLibro(copia);
        repo.auditar(null,"CLONAR_LIBRO","LIBRO",nuevoId);
        return nuevoId;
    }
    @Transactional
    public void desactivar(long id) {
        repo.bloquearLibro(id);
        if (repo.prestamosActivosLibro(id)>0) throw new IllegalStateException("No puedes retirar un libro con prestamos activos");
        repo.desactivarLibro(id);
        repo.auditar(null,"DESACTIVAR_LIBRO","LIBRO",id);
    }

    public void subirArchivo(long bookId,String formato,MultipartFile subida) throws IOException {
        repo.libro(bookId);
        String f=formato.toUpperCase();
        if (!ConfiguracionBiblioteca.getInstancia().getFormatos().contains(f)) throw new IllegalArgumentException("Formato no admitido");
        if (subida.isEmpty()) throw new IllegalArgumentException("El archivo esta vacio");
        String clave=UUID.randomUUID().toString();
        Path ruta=storage.resolve(clave).normalize();
        try {
            Files.copy(subida.getInputStream(),ruta);
            verificarFirma(ruta,f);
            String nombre=Path.of(subida.getOriginalFilename()==null?"libro."+f.toLowerCase():subida.getOriginalFilename()).getFileName().toString();
            repo.crearArchivo(bookId,f,clave,nombre,Files.size(ruta));
            repo.auditar(null,"SUBIR_ARCHIVO","LIBRO",bookId);
        } catch (Exception e) {
            Files.deleteIfExists(ruta);
            throw e;
        }
    }
    static void verificarFirma(Path ruta,String formato) throws IOException {
        byte[] prefijo;
        try (InputStream entrada=Files.newInputStream(ruta)) { prefijo=entrada.readNBytes(80); }
        if ("PDF".equals(formato) && (prefijo.length<5 || !new String(prefijo,0,5,StandardCharsets.US_ASCII).equals("%PDF-")))
            throw new IllegalArgumentException("El archivo no es PDF");
        if ("EPUB".equals(formato)) {
            try (ZipFile zip=new ZipFile(ruta.toFile())) {
                var entry=zip.getEntry("mimetype");
                if (entry==null) throw new IllegalArgumentException("El archivo no es EPUB");
                try (InputStream mime=zip.getInputStream(entry)) {
                    if (!new String(mime.readNBytes(32),StandardCharsets.US_ASCII).equals("application/epub+zip"))
                        throw new IllegalArgumentException("El archivo no es EPUB");
                }
            }
        }
        if ("MOBI".equals(formato) && (prefijo.length<68 || !new String(prefijo,60,8,StandardCharsets.US_ASCII).equals("BOOKMOBI")))
            throw new IllegalArgumentException("El archivo no es MOBI");
    }
    public ContenidoLibro contenido(long bookId,String formato) throws IOException {
        Archivo a=repo.archivo(bookId,formato);
        Path ruta=storage.resolve(a.claveArchivo()).normalize();
        if (!ruta.startsWith(storage) || !Files.isRegularFile(ruta)) throw new IllegalStateException("Archivo no disponible");
        return new ArchivoResourceAdapter(a,new UrlResource(ruta.toUri()));
    }
    @Transactional
    public long crearColeccion(String nombre,Long padreId) {
        if (nombre==null || nombre.isBlank()) throw new IllegalArgumentException("Nombre obligatorio");
        if (padreId!=null && repo.colecciones().stream().noneMatch(c -> c.id()==padreId)) throw new IllegalArgumentException("Coleccion padre no encontrada");
        long id=repo.crearColeccion(nombre.trim(),padreId);repo.auditar(null,"CREAR_COLECCION","COLECCION",id);return id;
    }
    @Transactional
    public void agregarLibro(long coleccionId,long libroId) {
        repo.libro(libroId);
        if (repo.colecciones().stream().noneMatch(c -> c.id()==coleccionId)) throw new IllegalArgumentException("Coleccion no encontrada");
        repo.agregarColeccionLibro(coleccionId,libroId);repo.auditar(null,"ASIGNAR_COLECCION","LIBRO",libroId);
    }
    @Transactional(readOnly=true)
    public List<ColeccionNodo> arbolColecciones() {
        return construirArbol(fichasActivas());
    }
    private Map<Long,Libro> fichasActivas() {
        Map<Long,Libro> libros=new java.util.LinkedHashMap<>();
        for (Libro libro:repo.librosActivos()) libros.put(libro.id(),libro);
        return libros;
    }
    @Transactional(readOnly=true)
    public InformeCatalogoVisitor.Resumen resumenCatalogo() {
        var fichas=fichasActivas();
        // El informe cuenta formatos cuyo archivo existe, no solo registros SQL.
        var disponibles=repo.archivosCatalogo().stream().filter(a -> {
            Path ruta=storage.resolve(a.claveArchivo()).normalize();
            return ruta.startsWith(storage) && Files.isRegularFile(ruta) && Files.isReadable(ruta);
        }).toList();
        return new InformeCatalogoVisitor(fichas,disponibles).analizar(construirArbol(fichas));
    }
    private List<ColeccionNodo> construirArbol(Map<Long,Libro> libros) {
        Map<Long,ColeccionNodo> nodos=new HashMap<>();
        List<Coleccion> todas=repo.colecciones();
        for (Coleccion c:todas) nodos.put(c.id(),new ColeccionNodo(c.id(),c.nombre()));
        List<ColeccionNodo> raices=new ArrayList<>();
        for (Coleccion c:todas) {
            ColeccionNodo nodo=nodos.get(c.id());
            if (c.padreId()==null) raices.add(nodo);
            else nodos.get(c.padreId()).agregar(nodo);
        }
        // Consultas por lote: evita una consulta SQL por libro o por coleccion.
        for (var asignacion:repo.asignaciones()) {
            Libro libro=libros.get(asignacion.libroId());
            ColeccionNodo nodo=nodos.get(asignacion.coleccionId());
            if (libro!=null && nodo!=null) nodo.agregar(new LibroHoja(libro.id(),libro.titulo()));
        }
        return raices;
    }
}
