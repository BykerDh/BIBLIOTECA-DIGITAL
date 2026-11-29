package com.biblioteca.patterns.behavioral.observer;

import com.biblioteca.repository.BibliotecaRepository;
import org.springframework.stereotype.Component;

@Component
public class AvisosGobierno implements ObservadorGobierno {
    private final BibliotecaRepository repo;
    public AvisosGobierno(BibliotecaRepository repo) { this.repo=repo; }
    @Override public void actualizar(EventoGobierno e) {
        if(e.destinatarioId()!=null)repo.notificar(e.destinatarioId(),"Actualizacion de tu cuenta: "+e.detalle());
    }
}
