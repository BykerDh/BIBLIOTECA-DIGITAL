package com.biblioteca.patterns.behavioral.strategy;

import com.biblioteca.domain.Models.Libro;
import com.biblioteca.repository.BibliotecaRepository;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class RecomendacionPersonalizada implements EstrategiaRecomendacion {
    private final BibliotecaRepository repo;
    public RecomendacionPersonalizada(BibliotecaRepository repo) { this.repo=repo; }
    @Override public List<Libro> recomendar(PerfilRecomendacion perfil) {
        // Pondera afinidad de genero, busquedas y valoraciones, limitando el resultado en SQL.
        return repo.recomendar(perfil.usuarioId(),perfil.genero(),perfil.busqueda(),perfil.catalogoCompleto());
    }
}
