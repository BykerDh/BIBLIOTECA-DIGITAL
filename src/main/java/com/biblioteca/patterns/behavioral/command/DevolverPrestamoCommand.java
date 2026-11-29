package com.biblioteca.patterns.behavioral.command;

import com.biblioteca.service.PrestamoReservaService;

public record DevolverPrestamoCommand(PrestamoReservaService receptor,long usuarioId,long prestamoId)
        implements ComandoBiblioteca {
    @Override public long ejecutar() {
        receptor.devolver(usuarioId,prestamoId);
        return prestamoId;
    }
}
