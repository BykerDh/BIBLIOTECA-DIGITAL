package com.biblioteca.patterns.behavioral.command;

import com.biblioteca.service.PrestamoReservaService;

public record CancelarReservaCommand(PrestamoReservaService receptor,long usuarioId,long reservaId)
        implements ComandoBiblioteca {
    @Override public long ejecutar() {
        receptor.cancelarReserva(usuarioId,reservaId);
        return reservaId;
    }
}
