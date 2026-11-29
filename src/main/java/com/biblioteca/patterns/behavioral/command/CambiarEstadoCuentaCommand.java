package com.biblioteca.patterns.behavioral.command;

import com.biblioteca.service.SuperadminService;

public record CambiarEstadoCuentaCommand(SuperadminService receptor,long usuarioId,boolean activo,long version,String motivo) implements ComandoBiblioteca {
    @Override public long ejecutar() { receptor.cambiarEstado(usuarioId,activo,version,motivo);return usuarioId; }
}
