package com.biblioteca.patterns.behavioral.strategy;

// Los datos de cada lector viajan en un valor inmutable; nunca en campos de un bean compartido.
public record PerfilRecomendacion(long usuarioId,String genero,String busqueda,boolean catalogoCompleto) {
    public PerfilRecomendacion {
        genero=genero==null?"":genero.trim();
        busqueda=busqueda==null?"":busqueda.trim();
    }
    public boolean tieneAfinidad() { return !genero.isBlank() || !busqueda.isBlank(); }
}
