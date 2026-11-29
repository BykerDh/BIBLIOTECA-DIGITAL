package com.biblioteca;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.biblioteca.domain.Models.*;
import com.biblioteca.patterns.behavioral.strategy.*;
import com.biblioteca.repository.BibliotecaRepository;
import com.biblioteca.service.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StrategyRecomendacionTest {
    private final BibliotecaRepository repo=mock(BibliotecaRepository.class);
    private final SuscripcionService planes=mock(SuscripcionService.class);
    private final RecomendacionPersonalizada personalizada=mock(RecomendacionPersonalizada.class);
    private final RecomendacionMejorValorada mejorValorada=mock(RecomendacionMejorValorada.class);
    private final RecomendacionService servicio=new RecomendacionService(repo,planes,personalizada,mejorValorada);
    private final Libro libro=new Libro(20,"Titulo","Autor","Novela","es","Descripcion",null,null,30,"BASICO",2,true);

    @BeforeEach void planVigente() {
        when(planes.planVigente(anyLong())).thenReturn(new Plan("BASICO","Basico",7,2,2,false));
    }
    @Test void lectorNuevoRecibeMejorValoradosYPersisteExactamenteEseResultado() {
        var perfil=new PerfilRecomendacion(1,"","",false);
        when(mejorValorada.recomendar(perfil)).thenReturn(List.of(libro));
        assertEquals(List.of(libro),servicio.paraUsuario(1));
        verify(repo).guardarRecomendaciones(1,List.of(libro));
        verifyNoInteractions(personalizada);
    }
    @Test void preferenciaExplicitaTienePrioridadSobreHistorial() {
        when(repo.preferencia(1)).thenReturn(Optional.of(" Novela "));
        when(repo.ultimaBusqueda(1)).thenReturn(Optional.of(" Autor "));
        var perfil=new PerfilRecomendacion(1,"Novela","Autor",false);
        when(personalizada.recomendar(perfil)).thenReturn(List.of(libro));
        assertEquals(List.of(libro),servicio.paraUsuario(1));
        verify(repo,never()).generoMejorValorado(1);
        verify(repo,never()).generoFavorito(1);
        verifyNoInteractions(mejorValorada);
    }
    @Test void historialDeValoracionesActivaPersonalizacion() {
        when(repo.generoMejorValorado(1)).thenReturn(Optional.of("Cuentos"));
        when(personalizada.recomendar(new PerfilRecomendacion(1,"Cuentos","",false))).thenReturn(List.of(libro));
        assertEquals(List.of(libro),servicio.paraUsuario(1));
        verifyNoInteractions(mejorValorada);
    }
    @Test void soloUnaBusquedaTambienPermitePersonalizar() {
        when(repo.ultimaBusqueda(1)).thenReturn(Optional.of("Cervantes"));
        when(personalizada.recomendar(new PerfilRecomendacion(1,"","Cervantes",false))).thenReturn(List.of(libro));
        assertEquals(List.of(libro),servicio.paraUsuario(1));
        verifyNoInteractions(mejorValorada);
    }
    @Test void cambiarDeUsuarioNoReutilizaPreferenciasDelAnterior() {
        when(repo.preferencia(1)).thenReturn(Optional.of("Novela"));
        when(personalizada.recomendar(new PerfilRecomendacion(1,"Novela","",false))).thenReturn(List.of(libro));
        when(mejorValorada.recomendar(new PerfilRecomendacion(2,"","",false))).thenReturn(List.of());
        servicio.paraUsuario(1);
        assertEquals(List.of(),servicio.paraUsuario(2));
        verify(repo).guardarRecomendaciones(2,List.of());
    }
    @Test void suscripcionNoVigenteImpideRecomendarYPersistir() {
        when(planes.planVigente(1)).thenThrow(new IllegalStateException("Suscripcion vencida"));
        assertThrows(IllegalStateException.class,()->servicio.paraUsuario(1));
        verifyNoInteractions(personalizada,mejorValorada);
        verify(repo,never()).guardarRecomendaciones(anyLong(),anyList());
    }
}
