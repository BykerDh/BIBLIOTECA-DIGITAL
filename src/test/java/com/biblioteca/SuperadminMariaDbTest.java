package com.biblioteca;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.biblioteca.repository.BibliotecaRepository;
import com.biblioteca.service.*;
import com.biblioteca.patterns.behavioral.command.*;
import java.io.*;
import java.time.LocalDateTime;
import java.util.*;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties="app.vencimientos.habilitados=false")
@Transactional
@EnabledIfEnvironmentVariable(named="BIBLIOTECA_DB_TEST",matches="true")
class SuperadminMariaDbTest {
    @Autowired SuperadminService gobierno;
    @Autowired GestionCatalogoService gestion;
    @Autowired CatalogoService catalogo;
    @Autowired BibliotecaRepository repo;
    @Autowired JdbcTemplate jdbc;
    @Autowired WebApplicationContext context;
    @Autowired PrestamoReservaService circulacion;
    @Autowired UserDetailsService detalles;
    @Autowired SuperadminInicializador inicializador;
    @Autowired EjecutorComandos comandos;
    MockMvc mvc;
    String superior;
    @BeforeEach void preparar() {
        SecurityContextHolder.clearContext();mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        superior=jdbc.queryForObject("SELECT email FROM usuarios WHERE rol='SUPERADMIN'",String.class);
    }
    @AfterEach void limpiar() { SecurityContextHolder.clearContext(); }
    private long cuenta(String rol) {
        long id=repo.crearUsuario("Prueba acceso",UUID.randomUUID()+"@example.invalid","no-login",rol);
        repo.guardarSuscripcion(id,"BASICO",LocalDateTime.now().minusDays(1),LocalDateTime.now().plusDays(30));return id;
    }
    private long libro() { return catalogo.crear("Prueba gobierno","Autor","Prueba","es","Descripcion",null,null,20,"BASICO",1); }
    private UsernamePasswordAuthenticationToken autenticacion(String email) {
        var detalle=detalles.loadUserByUsername(email);
        return UsernamePasswordAuthenticationToken.authenticated(detalle,null,detalle.getAuthorities());
    }
    private void superior() { SecurityContextHolder.getContext().setAuthentication(autenticacion(superior)); }
    private long version(long id) {return jdbc.queryForObject("SELECT version_seguridad FROM usuarios WHERE id=?",Long.class,id);}

    @Test void usuarioYAdministradorNoAccedenAlPanelNiASusMutaciones() throws Exception {
        for(String rol:List.of("USER","ADMIN")) {
            String correo=repo.usuarioPorId(cuenta(rol)).email();
            for(String ruta:List.of("","/cuentas","/planes","/catalogo","/auditoria","/auditoria/excel"))
                mvc.perform(get("/superadmin"+ruta).with(user(correo).roles(rol))).andExpect(status().isForbidden());
            mvc.perform(post("/superadmin/cuentas/1/rol").with(user(correo).roles(rol)).with(csrf())
                    .param("rol","ADMIN").param("version","0").param("motivo","Intento no autorizado")).andExpect(status().isForbidden());
            SecurityContextHolder.getContext().setAuthentication(autenticacion(correo));
            assertThrows(AccessDeniedException.class,()->gobierno.cuentas("",0));SecurityContextHolder.clearContext();
        }
        mvc.perform(get("/superadmin")).andExpect(status().is3xxRedirection());
    }
    @Test void panelCompletoYExcelSoloSeRenderizanParaSuperadministrador() throws Exception {
        long libro=libro();
        for(String ruta:List.of("","/cuentas","/planes","/catalogo","/auditoria","/libros/"+libro))
            mvc.perform(get("/superadmin"+ruta).with(user(superior).roles("SUPERADMIN")))
                    .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Cuida el espacio de todos")));
        var salida=mvc.perform(get("/superadmin/auditoria/excel").with(user(superior).roles("SUPERADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try(var excel=WorkbookFactory.create(new ByteArrayInputStream(salida))) {
            assertEquals("Responsable",excel.getSheetAt(0).getRow(1).getCell(2).getStringCellValue());
        }
    }
    @Test void cambiarRolRevocaSesionRegistraActorYNotifica() throws Exception {
        long id=cuenta("USER");String email=repo.usuarioPorId(id).email();var sesionAnterior=autenticacion(email);
        superior();comandos.ejecutar(new CambiarRolCommand(gobierno,id,"ADMIN",0,"Asignacion de responsabilidad"));
        assertEquals("ADMIN",repo.usuarioPorId(id).rol());assertEquals(1,version(id));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM auditoria WHERE usuario_id=(SELECT id FROM usuarios WHERE email=?) AND entidad_id=? AND accion='CAMBIAR_ROL'",Integer.class,superior,id));
        assertTrue(repo.notificaciones(id).getFirst().mensaje().contains("USER → ADMIN"));
        mvc.perform(get("/mi-cuenta").with(authentication(sesionAnterior))).andExpect(redirectedUrl("/login?sesionRevocada"));
        superior();gobierno.cambiarRol(id,"USER",1,"Retiro de responsabilidad");
        // Aunque vuelve al mismo rol, la version invalida las credenciales de la sesion inicial.
        mvc.perform(get("/mi-cuenta").with(authentication(sesionAnterior))).andExpect(redirectedUrl("/login?sesionRevocada"));
    }
    @Test void suspenderYReactivarConservaPrestamosPeroInvalidaSesiones() throws Exception {
        long id=cuenta("USER"),libro=libro();String email=repo.usuarioPorId(id).email();long p=circulacion.prestar(id,libro);
        var sesionAnterior=autenticacion(email);superior();
        comandos.ejecutar(new CambiarEstadoCuentaCommand(gobierno,id,false,0,"Revision de la cuenta"));
        assertFalse(repo.usuarioPorId(id).activo());assertFalse(detalles.loadUserByUsername(email).isEnabled());
        assertNull(repo.prestamo(p).devueltoEn());
        mvc.perform(get("/mi-cuenta").with(authentication(sesionAnterior))).andExpect(redirectedUrl("/login?sesionRevocada"));
        superior();gobierno.cambiarEstado(id,true,1,"Revision completada");assertTrue(repo.usuarioPorId(id).activo());
        mvc.perform(get("/mi-cuenta").with(authentication(sesionAnterior))).andExpect(redirectedUrl("/login?sesionRevocada"));
        mvc.perform(get("/mi-cuenta").with(authentication(autenticacion(email)))).andExpect(status().isOk());
    }
    @Test void cuentaUnicaNoSeDuplicaNiSeSuspendeNiSeDegrada() {
        superior();long id=repo.usuarioPorEmail(superior).orElseThrow().id();
        assertThrows(IllegalArgumentException.class,()->gobierno.cambiarEstado(id,false,version(id),"Intento de suspension"));
        assertThrows(IllegalArgumentException.class,()->gobierno.cambiarRol(id,"ADMIN",version(id),"Intento de degradacion"));
        long normal=cuenta("USER");assertThrows(IllegalArgumentException.class,()->gobierno.cambiarRol(normal,"SUPERADMIN",0,"Intento de duplicacion"));
        assertThrows(DataIntegrityViolationException.class,()->cuenta("SUPERADMIN"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM usuarios WHERE rol='SUPERADMIN'",Integer.class));
    }
    @Test void inicializadorEsIdempotenteYContrasenaEstaCifrada() {
        String hash=repo.usuarioPorEmail(superior).orElseThrow().passwordHash();
        inicializador.run(null);inicializador.run(null);
        assertEquals(hash,repo.usuarioPorEmail(superior).orElseThrow().passwordHash());
        assertTrue(hash.startsWith("$2"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM usuarios WHERE rol='SUPERADMIN'",Integer.class));
    }
    @Test void rechazaCsrfYRegistroPublicoNoPermiteElegirRol() throws Exception {
        long id=cuenta("USER");
        mvc.perform(post("/superadmin/cuentas/"+id+"/rol").with(user(superior).roles("SUPERADMIN"))
                .param("rol","ADMIN").param("version","0").param("motivo","Cambio sin proteccion")).andExpect(status().isForbidden());
        String email=UUID.randomUUID()+"@example.invalid";
        mvc.perform(post("/registrarse").with(csrf()).param("nombre","Prueba registro").param("email",email)
                .param("password","Prueba temporal 2026!").param("rol","SUPERADMIN")).andExpect(status().is3xxRedirection());
        assertEquals("USER",repo.usuarioPorEmail(email).orElseThrow().rol());
    }
    @Test void administradorEditaMetadatosPeroNoLicenciasAccesoNiRetiro() throws Exception {
        long id=libro(),admin=cuenta("ADMIN");String email=repo.usuarioPorId(admin).email();
        SecurityContextHolder.getContext().setAuthentication(autenticacion(email));
        gestion.guardar(id,0L,"Titulo nuevo","Autor","Prueba","es","Descripcion",null,null,20,"BASICO",1);
        assertEquals("Titulo nuevo",repo.libro(id).titulo());
        assertEquals(admin,jdbc.queryForObject("SELECT usuario_id FROM auditoria WHERE entidad_id=? AND accion='ACTUALIZAR_LIBRO' ORDER BY id DESC LIMIT 1",Long.class,id));
        assertThrows(AccessDeniedException.class,()->gestion.guardar(id,1L,"Alterado","Autor","Prueba","es","Descripcion",null,null,20,"BASICO",10));
        assertThrows(AccessDeniedException.class,()->gestion.guardar(id,1L,"Alterado","Autor","Prueba","es","Descripcion",null,null,20,"PREMIUM",1));
        assertThrows(AccessDeniedException.class,()->gestion.retirar(id,1,"Retiro indebido"));
        mvc.perform(post("/superadmin/libros/"+id+"/retirar").with(user(email).roles("ADMIN")).with(csrf()).param("version","1").param("motivo","Retiro indebido")).andExpect(status().isForbidden());
        mvc.perform(post("/admin/libros/"+id+"/retirar").with(user(email).roles("ADMIN")).with(csrf()).param("version","1").param("motivo","Ruta anterior eliminada")).andExpect(status().isNotFound());
        assertEquals(1,repo.libro(id).licencias());
    }
    @Test void controlaCatalogoSinRomperPrestamosNiPermitirVersionesViejas() {
        long id=libro(),u=cuenta("USER");long p=circulacion.prestar(u,id);superior();
        assertThrows(IllegalStateException.class,()->gestion.retirar(id,0,"Libro con prestamo"));
        gestion.politica(id,0,3,"BASICO","Ampliacion de licencias");assertEquals(3,repo.libro(id).licencias());
        assertThrows(IllegalStateException.class,()->gestion.politica(id,0,5,"BASICO","Formulario desactualizado"));
        circulacion.devolver(u,p);gestion.retirar(id,1,"Retiro del ejemplar de prueba");
        assertEquals(false,jdbc.queryForObject("SELECT activo FROM libros WHERE id=?",Boolean.class,id));
        assertNotNull(repo.prestamo(p));
    }
    @Test void politicaSeAplicaANuevosPrestamosYConservaVencimientos() {
        long id=cuenta("USER"),libro=libro();long previo=circulacion.prestar(id,libro);var fecha=repo.prestamo(previo).venceEn();
        superior();var politica=gobierno.politicas().stream().filter(p->p.codigo().equals("BASICO")).findFirst().orElseThrow();
        gobierno.cambiarPolitica("BASICO",12,1,1,politica.version(),"Ajuste temporal de prueba");
        assertEquals(fecha,repo.prestamo(previo).venceEn());
        long segundo=libro();assertThrows(IllegalStateException.class,()->circulacion.prestar(id,segundo));
        circulacion.devolver(id,previo);long nuevo=circulacion.prestar(id,segundo);var prestamo=repo.prestamo(nuevo);
        assertEquals(prestamo.prestadoEn().plusDays(12),prestamo.venceEn());
        assertThrows(IllegalStateException.class,()->gobierno.cambiarPolitica("BASICO",14,2,2,politica.version(),"Formulario desactualizado"));
    }
    @Test void rechazaMotivosVaciosYVersionesViejasSinCambiarDatos() {
        long id=cuenta("USER");superior();
        assertThrows(IllegalArgumentException.class,()->gobierno.cambiarEstado(id,false,0," "));
        assertThrows(IllegalStateException.class,()->gobierno.cambiarRol(id,"ADMIN",99,"Version inexistente"));
        assertEquals("USER",repo.usuarioPorId(id).rol());assertTrue(repo.usuarioPorId(id).activo());assertEquals(0,version(id));
    }
    @Test void sesionAdmiteCorreosLargosYSeRevocaAlSuspenderLaCuenta() {
        long id=cuenta("USER");String correo="lector"+"x".repeat(50)+"@"+"d".repeat(60)+".example.invalid";
        jdbc.update("UPDATE usuarios SET email=? WHERE id=?",correo,id);
        String primaria=UUID.randomUUID().toString(),sesion=UUID.randomUUID().toString();long ahora=System.currentTimeMillis();
        jdbc.update("INSERT INTO SPRING_SESSION(PRIMARY_ID,SESSION_ID,CREATION_TIME,LAST_ACCESS_TIME,MAX_INACTIVE_INTERVAL,EXPIRY_TIME,PRINCIPAL_NAME) VALUES(?,?,?,?,1800,?,?)",
                primaria,sesion,ahora,ahora,ahora+1800000,correo);
        assertEquals(correo,jdbc.queryForObject("SELECT PRINCIPAL_NAME FROM SPRING_SESSION WHERE PRIMARY_ID=?",String.class,primaria));
        superior();gobierno.cambiarEstado(id,false,0,"Verificar revocacion con correo largo");
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION WHERE PRIMARY_ID=?",Integer.class,primaria));
    }
}
