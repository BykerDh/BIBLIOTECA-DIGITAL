package com.biblioteca.patterns.behavioral.command;

import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class EjecutorComandos {
    // No conserva comandos ni datos de usuarios entre solicitudes concurrentes.
    public long ejecutar(ComandoBiblioteca comando) {
        return Objects.requireNonNull(comando,"El comando es obligatorio").ejecutar();
    }
}
