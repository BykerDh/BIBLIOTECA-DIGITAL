package com.biblioteca.patterns.behavioral.observer;

public record EventoGobierno(long actorId,Long destinatarioId,String accion,String entidad,long referenciaId,String detalle) {}
