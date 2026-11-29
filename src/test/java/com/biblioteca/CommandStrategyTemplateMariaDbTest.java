package com.biblioteca;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.biblioteca.patterns.behavioral.strategy.*;
import com.biblioteca.patterns.structural.facade.BibliotecaFacade;
import com.biblioteca.repository.BibliotecaRepository;
import com.biblioteca.service.*;
import java.io.*;
import java.time.LocalDateTime;
import java.util.*;
import org.apache.poi.ss.usermodel.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties="app.vencimientos.habilitados=false")
@Transactional
@EnabledIfEnvironmentVariable(named="BIBLIOTECA_DB_TEST",matches="true")
class CommandStrategyTemplateMariaDbTest {
    @Autowired BibliotecaFacade biblioteca;
    @Autowired BibliotecaRepository repo;
    @Autowired CatalogoService catalogo;
    @Autowired RecomendacionPersonalizada personalizada;
    @Autowired RecomendacionMejorValorada mejorValorada;
    @Autowired ReportesService reportes;
    @Autowired JdbcTemplate jdbc;
    @Autowired WebApplicationContext context;

    private long usuario() {
        long id=repo.crearUsuario("Prueba patrones",UUID.randomUUID()+"@example.invalid","no-login","USER");
        repo.guardarSuscripcion(id,"BASICO",LocalDateTime.now().minusDays(1),LocalDateTime.now().plusDays(30));
        return id;
    }
    private long libro(String titulo,String genero,String plan) {
        return catalogo.crear(titulo,"Autor",genero,"es","Prueba de integracion",null,null,30,plan,1);
    }
    @Test void cuatroComandosCompletanCirculacionSinPerderAvisosNiTurnos() {
        long a=usuario(),b=usuario(),libro=libro("Command "+UUID.randomUUID(),"Prueba","BASICO");
        long prestamo=biblioteca.prestar(a,libro),reserva=biblioteca.reservar(b,libro);
        biblioteca.cancelarReserva(b,reserva);
        assertEquals("CANCELADA",repo.reservasUsuario(b).stream().filter(r->r.id()==reserva).findFirst().orElseThrow().estado());
        long siguiente=biblioteca.reservar(b,libro);
        biblioteca.devolver(a,prestamo);
        assertEquals("DEVUELTO",repo.prestamo(prestamo).estado());
        assertTrue(repo.notificaciones(b).stream().anyMatch(n->n.mensaje().equals("Ya puedes solicitar el prestamo de "+repo.libro(libro).titulo())));
        long nuevo=biblioteca.prestar(b,libro);
        assertEquals(b,repo.prestamo(nuevo).usuarioId());
        assertEquals("COMPLETADA",repo.reservasUsuario(b).stream().filter(r->r.id()==siguiente).findFirst().orElseThrow().estado());
        assertEquals(1,repo.prestamosActivosLibro(libro));
        assertThrows(IllegalStateException.class,()->biblioteca.prestar(b,libro));
        assertEquals(1,repo.prestamosActivosLibro(libro));
    }
    @Test void botonesWebUsanIdentidadAutenticadaYRechazanAccionesSobreOtroUsuario() throws Exception {
        long a=usuario(),b=usuario(),libro=libro("Seguridad Command", "Prueba","BASICO");
        long p=biblioteca.prestar(a,libro),r=biblioteca.reservar(b,libro);
        var mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String correoA=repo.usuarioPorId(a).email(),correoB=repo.usuarioPorId(b).email();
        mvc.perform(post("/prestamos/"+p+"/devolver").with(user(correoB)).with(csrf()).param("userId",String.valueOf(a)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/reservas/"+r+"/cancelar").with(user(correoA)).with(csrf()).param("userId",String.valueOf(b)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/prestamos/"+p+"/devolver").with(user(correoA))).andExpect(status().isForbidden());
        assertNull(repo.prestamo(p).devueltoEn());
        assertEquals("PENDIENTE",repo.reservasUsuario(b).getFirst().estado());
        mvc.perform(post("/reservas/"+r+"/cancelar").with(user(correoB)).with(csrf())).andExpect(status().is3xxRedirection());
        mvc.perform(post("/prestamos/"+p+"/devolver").with(user(correoA)).with(csrf())).andExpect(status().is3xxRedirection());
        mvc.perform(post("/libros/"+libro+"/prestar").with(user(correoB)).with(csrf())).andExpect(status().is3xxRedirection());
        mvc.perform(post("/libros/"+libro+"/reservar").with(user(correoA)).with(csrf())).andExpect(status().is3xxRedirection());
        assertTrue(repo.tienePrestamo(b,libro));assertTrue(repo.yaReservado(a,libro));
    }
    @Test void estrategiasOrdenanDistintoPeroRespetanPlanRetiradosYLibrosLeidos() {
        long u=usuario(),votante=usuario();
        // Aisla los candidatos sin alterar libros de otros lectores. Todo se revierte al finalizar.
        jdbc.update("INSERT INTO prestamos(usuario_id,libro_id,prestado_en,vence_en,devuelto_en) SELECT ?,id,DATE_SUB(NOW(),INTERVAL 2 DAY),DATE_ADD(NOW(),INTERVAL 5 DAY),DATE_SUB(NOW(),INTERVAL 1 DAY) FROM libros",u);
        long afin=libro("Afinidad", "Genero singular","BASICO");
        long popular=libro("Mejor valorado","Otro","BASICO");
        long premium=libro("Solo premium","Genero singular","PREMIUM");
        long retirado=libro("Retirado","Genero singular","BASICO");
        repo.valorar(votante,afin,3);repo.valorar(votante,popular,5);repo.valorar(votante,premium,5);
        repo.desactivarLibro(retirado);
        var perfil=new PerfilRecomendacion(u,"Genero singular","",false);
        assertEquals(List.of(afin,popular),personalizada.recomendar(perfil).stream().map(l->l.id()).toList());
        assertEquals(List.of(popular,afin),mejorValorada.recomendar(perfil).stream().map(l->l.id()).toList());
        assertEquals(premium,personalizada.recomendar(new PerfilRecomendacion(u,"Genero singular","",true)).getFirst().id());
        long p=biblioteca.prestar(u,afin);biblioteca.devolver(u,p);
        assertEquals(List.of(popular),personalizada.recomendar(perfil).stream().map(l->l.id()).toList());
    }
    @Test void templatesGeneranReportesVaciosValidosYRechazanFiltrosExcesivos() throws Exception {
        for(var seccion:ReportesService.Seccion.values()) {
            var salida=new ByteArrayOutputStream();
            reportes.exportar(seccion,"sin-coincidencias-"+UUID.randomUUID(),salida);
            try(var libro=WorkbookFactory.create(new ByteArrayInputStream(salida.toByteArray()))) {
                var hoja=libro.getSheetAt(0);
                assertTrue(hoja.getRow(0).getCell(0).getStringCellValue().startsWith("Biblioteca UTS"));
                assertEquals(1,hoja.getLastRowNum());
                assertEquals(seccion.columnas().size(),hoja.getRow(1).getLastCellNum());
                assertEquals(2,hoja.getPaneInformation().getHorizontalSplitPosition());
            }
            var invalida=new ByteArrayOutputStream();
            assertThrows(IllegalArgumentException.class,()->reportes.exportar(seccion,"x".repeat(201),invalida));
            assertEquals(0,invalida.size());
        }
    }
}
