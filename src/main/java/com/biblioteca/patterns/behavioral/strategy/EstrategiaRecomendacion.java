package com.biblioteca.patterns.behavioral.strategy;

import com.biblioteca.domain.Models.Libro;
import java.util.List;

public interface EstrategiaRecomendacion {
    List<Libro> recomendar(PerfilRecomendacion perfil);
}
