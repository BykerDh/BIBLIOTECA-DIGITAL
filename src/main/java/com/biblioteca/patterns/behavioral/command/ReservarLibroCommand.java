package com.biblioteca.patterns.behavioral.command;

import com.biblioteca.service.PrestamoReservaService;

public record ReservarLibroCommand(PrestamoReservaService receptor,long usuarioId,long libroId)
        implements ComandoBiblioteca {
    @Override public long ejecutar() { return receptor.reservar(usuarioId,libroId); }
}
