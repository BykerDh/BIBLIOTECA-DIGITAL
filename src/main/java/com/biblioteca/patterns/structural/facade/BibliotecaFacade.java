package com.biblioteca.patterns.structural.facade;

import com.biblioteca.domain.Models.*;
import com.biblioteca.patterns.behavioral.command.*;
import com.biblioteca.service.*;
import java.io.IOException;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

// Facade ofrece a los controladores operaciones completas de biblioteca.
@Service
public class BibliotecaFacade {
    private final CatalogoService catalogo;
    private final PrestamoReservaService circulacion;
    private final SuscripcionService suscripciones;
    private final RecomendacionService recomendaciones;
    private final LecturaService lectura;
    private final EjecutorComandos comandos;
    public BibliotecaFacade(CatalogoService catalogo,PrestamoReservaService circulacion,
                            SuscripcionService suscripciones,RecomendacionService recomendaciones,LecturaService lectura,
                            EjecutorComandos comandos) {
        this.catalogo=catalogo; this.circulacion=circulacion; this.suscripciones=suscripciones;
        this.recomendaciones=recomendaciones; this.lectura=lectura; this.comandos=comandos;
    }
    public List<Libro> buscar(String q,int pagina) { return catalogo.buscar(q,pagina); }
    public int total(String q) { return catalogo.total(q); }
    public Libro libro(long id) { return catalogo.libro(id); }
    public List<Archivo> archivos(long id) { return catalogo.archivos(id); }
    public int disponibles(Libro libro) { return circulacion.disponibles(libro); }
    public long prestar(long userId,long bookId) {
        return comandos.ejecutar(new PrestarLibroCommand(circulacion,userId,bookId));
    }
    public void devolver(long userId,long loanId) {
        comandos.ejecutar(new DevolverPrestamoCommand(circulacion,userId,loanId));
    }
    public long reservar(long userId,long bookId) {
        return comandos.ejecutar(new ReservarLibroCommand(circulacion,userId,bookId));
    }
    public void cancelarReserva(long userId,long reservationId) {
        comandos.ejecutar(new CancelarReservaCommand(circulacion,userId,reservationId));
    }
    public List<Prestamo> prestamos(long userId) { return circulacion.prestamos(userId); }
    public List<Reserva> reservas(long userId) { return circulacion.reservas(userId); }
    public List<Libro> recomendaciones(long userId) { return recomendaciones.paraUsuario(userId); }
    public Suscripcion suscripcion(long userId) { return suscripciones.actual(userId); }
    public List<Plan> planes() { return suscripciones.planes(); }
    public void cambiarPlan(long userId,String codigo) { suscripciones.cambiarPlan(userId,codigo); }
    public ResponseEntity<Resource> leer(long userId,long bookId,String formato,String modo) throws IOException {
        return lectura.entregar(userId,bookId,formato,modo);
    }
    public void validarLectura(long userId,long bookId) { lectura.validarAcceso(userId,bookId); }
}
