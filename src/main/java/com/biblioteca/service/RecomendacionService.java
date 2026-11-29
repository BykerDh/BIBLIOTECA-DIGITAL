package com.biblioteca.service;

import com.biblioteca.domain.Models.Libro;
import com.biblioteca.patterns.behavioral.strategy.*;
import com.biblioteca.repository.BibliotecaRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecomendacionService {
    private final BibliotecaRepository repo;
    private final SuscripcionService suscripciones;
    private final EstrategiaRecomendacion personalizada;
    private final EstrategiaRecomendacion mejorValorada;
    public RecomendacionService(BibliotecaRepository repo,SuscripcionService suscripciones,
                                RecomendacionPersonalizada personalizada,RecomendacionMejorValorada mejorValorada) {
        this.repo=repo; this.suscripciones=suscripciones;
        this.personalizada=personalizada; this.mejorValorada=mejorValorada;
    }
    @Transactional
    public List<Libro> paraUsuario(long userId) {
        repo.bloquearUsuario(userId);
        String genero=repo.preferencia(userId).or(() -> repo.generoMejorValorado(userId))
                .or(() -> repo.generoFavorito(userId)).orElse("");
        String busqueda=repo.ultimaBusqueda(userId).orElse("");
        var perfil=new PerfilRecomendacion(userId,genero,busqueda,suscripciones.planVigente(userId).catalogoCompleto());
        // Strategy elige el algoritmo por solicitud, sin cambiar el estado compartido del servicio.
        EstrategiaRecomendacion estrategia=perfil.tieneAfinidad()?personalizada:mejorValorada;
        var libros=estrategia.recomendar(perfil);
        repo.guardarRecomendaciones(userId,libros);
        return libros;
    }
    @Transactional
    public void preferir(long userId,String genero) {
        if (genero==null || genero.isBlank() || genero.length()>100) throw new IllegalArgumentException("Genero invalido");
        repo.guardarPreferencia(userId,genero.trim());
    }
    @Transactional
    public void valorar(long userId,long bookId,int puntos) {
        if (puntos<1 || puntos>5) throw new IllegalArgumentException("La valoracion debe estar entre 1 y 5");
        repo.libro(bookId);
        repo.valorar(userId,bookId,puntos);
    }
}
