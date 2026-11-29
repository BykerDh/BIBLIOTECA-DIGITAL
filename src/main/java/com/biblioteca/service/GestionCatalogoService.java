package com.biblioteca.service;

import com.biblioteca.repository.BibliotecaRepository;
import com.biblioteca.security.AccesoActual;
import com.biblioteca.patterns.behavioral.observer.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;

// Limite de confianza de las operaciones administrativas, reutilizando el catalogo y sus patrones.
@Service
@PreAuthorize("hasAnyRole('ADMIN','SUPERADMIN')")
public class GestionCatalogoService {
    private final CatalogoService catalogo;
    private final BibliotecaRepository repo;
    private final AccesoActual acceso;
    private final PublicadorGobierno eventos;
    public GestionCatalogoService(CatalogoService catalogo,BibliotecaRepository repo,AccesoActual acceso,PublicadorGobierno eventos) {
        this.catalogo=catalogo;this.repo=repo;this.acceso=acceso;this.eventos=eventos;
    }
    @Transactional public long guardar(Long id,Long version,String titulo,String autor,String genero,String idioma,String descripcion,
            String isbn,String editorial,Integer paginas,String accesoMinimo,int licencias) {
        acceso.administrador();
        if(id==null) {
            if(licencias!=1 || !"BASICO".equals(accesoMinimo))throw new AccessDeniedException("Los libros nuevos inician con una licencia y acceso Basico. La politica se cambia en Superadministracion");
            return catalogo.crear(titulo,autor,genero,idioma,descripcion,isbn,editorial,paginas,"BASICO",1);
        }
        repo.bloquearLibro(id);var anterior=repo.libro(id);
        if(licencias!=anterior.licencias() || !anterior.accesoMinimo().equals(accesoMinimo))
            throw new AccessDeniedException("Las licencias y el acceso se cambian exclusivamente en Superadministracion");
        if(version==null)throw new IllegalArgumentException("Recarga la ficha antes de guardar");
        catalogo.actualizar(id,version,titulo,autor,genero,idioma,descripcion,isbn,editorial,paginas,accesoMinimo,licencias);
        return id;
    }
    @Transactional public void deshacer(long id,long version) { acceso.administrador();catalogo.deshacer(id,version); }
    @Transactional public long clonar(long id,String titulo) {
        acceso.administrador();long nuevo=catalogo.clonar(id,titulo);var libro=repo.libro(nuevo);
        // La nueva ficha no hereda autorizaciones especiales ni capacidad de prestamo del original.
        catalogo.actualizar(nuevo,0,libro.titulo(),libro.autor(),libro.genero(),libro.idioma(),libro.descripcion(),
                libro.isbn(),libro.editorial(),libro.paginas(),"BASICO",1);
        return nuevo;
    }
    @Transactional(rollbackFor=IOException.class) public void subir(long id,String formato,MultipartFile archivo) throws IOException {
        acceso.administrador();catalogo.subirArchivo(id,formato,archivo);
    }
    @Transactional public void crearColeccion(String nombre,Long padre) { acceso.administrador();catalogo.crearColeccion(nombre,padre); }
    @Transactional public void asignar(long coleccion,long libro) { acceso.administrador();catalogo.agregarLibro(coleccion,libro); }
    @PreAuthorize("hasRole('SUPERADMIN')") @Transactional
    public void politica(long id,long version,int licencias,String plan,String razon) {
        long actor=acceso.superadministrador().id();String motivo=motivo(razon);
        if(licencias<1 || licencias>100000 || !("BASICO".equals(plan)||"PREMIUM".equals(plan)))
            throw new IllegalArgumentException("Indica un plan valido y entre 1 y 100000 licencias");
        repo.bloquearLibro(id);var libro=repo.libro(id);
        catalogo.actualizar(id,version,libro.titulo(),libro.autor(),libro.genero(),libro.idioma(),libro.descripcion(),
                libro.isbn(),libro.editorial(),libro.paginas(),plan,licencias);
        eventos.publicar(new EventoGobierno(actor,null,"POLITICA_LIBRO","LIBRO",id,
                "Licencias "+libro.licencias()+" → "+licencias+"; acceso "+libro.accesoMinimo()+" → "+plan+". Motivo: "+motivo));
    }
    @PreAuthorize("hasRole('SUPERADMIN')") @Transactional
    public void retirar(long id,long version,String razon) {
        long actor=acceso.superadministrador().id();String motivo=motivo(razon);
        repo.bloquearLibro(id);
        if(catalogo.versionFicha(id)!=version)throw new IllegalStateException("La ficha cambio. Recarga antes de retirar el libro");
        catalogo.desactivar(id);
        eventos.publicar(new EventoGobierno(actor,null,"RETIRO_CATALOGO","LIBRO",id,"Motivo: "+motivo));
    }
    private String motivo(String valor) {
        if(valor==null || valor.trim().length()<5 || valor.trim().length()>300)throw new IllegalArgumentException("Escribe un motivo entre 5 y 300 caracteres");
        return valor.trim();
    }
}
