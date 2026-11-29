package com.biblioteca.patterns.behavioral.strategy;

import com.biblioteca.domain.Models.Libro;
import com.biblioteca.repository.BibliotecaRepository;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class RecomendacionMejorValorada implements EstrategiaRecomendacion {
    private final BibliotecaRepository repo;
    public RecomendacionMejorValorada(BibliotecaRepository repo) { this.repo=repo; }
    @Override public List<Libro> recomendar(PerfilRecomendacion perfil) {
        // Sin preferencias ni historial: media de valoraciones, cantidad de votos y novedades.
        return repo.recomendarMejorValorados(perfil.usuarioId(),perfil.catalogoCompleto());
    }
}
