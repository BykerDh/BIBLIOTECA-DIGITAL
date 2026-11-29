package com.biblioteca.patterns.behavioral.observer;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class PublicadorGobierno {
    private final List<ObservadorGobierno> observadores;
    public PublicadorGobierno(List<ObservadorGobierno> observadores) { this.observadores=List.copyOf(observadores); }
    // Sin tareas asincronas: auditoria y notificacion se confirman en la misma transaccion.
    public void publicar(EventoGobierno evento) { observadores.forEach(o->o.actualizar(evento)); }
}
