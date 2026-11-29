package com.biblioteca.patterns.behavioral.command;

import com.biblioteca.service.PrestamoReservaService;

// El receptor mantiene las reglas del plan, los bloqueos y la transaccion de MariaDB.
public record PrestarLibroCommand(PrestamoReservaService receptor,long usuarioId,long libroId)
        implements ComandoBiblioteca {
    @Override public long ejecutar() { return receptor.prestar(usuarioId,libroId); }
}
