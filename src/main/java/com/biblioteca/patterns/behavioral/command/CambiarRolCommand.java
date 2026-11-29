package com.biblioteca.patterns.behavioral.command;

import com.biblioteca.service.SuperadminService;

public record CambiarRolCommand(SuperadminService receptor,long usuarioId,String rol,long version,String motivo) implements ComandoBiblioteca {
    @Override public long ejecutar() { receptor.cambiarRol(usuarioId,rol,version,motivo);return usuarioId; }
}
