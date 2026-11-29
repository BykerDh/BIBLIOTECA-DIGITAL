package com.biblioteca.patterns.behavioral.command;

// Command representa una solicitud completa. El resultado es el ID del registro afectado.
public interface ComandoBiblioteca {
    long ejecutar();
}
