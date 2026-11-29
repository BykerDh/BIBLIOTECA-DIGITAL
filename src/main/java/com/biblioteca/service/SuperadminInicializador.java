package com.biblioteca.service;

import com.biblioteca.repository.BibliotecaRepository;
import java.time.LocalDateTime;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SuperadminInicializador implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final BibliotecaRepository repo;
    private final PasswordEncoder encoder;
    private final String email,password;
    public SuperadminInicializador(JdbcTemplate jdbc,BibliotecaRepository repo,PasswordEncoder encoder,
            @Value("${app.superadmin.email:}") String email,@Value("${app.superadmin.password:}") String password) {
        this.jdbc=jdbc;this.repo=repo;this.encoder=encoder;this.email=email;this.password=password;
    }
    @Override @Transactional public void run(ApplicationArguments args) {
        if(email.isBlank() && password.isBlank())return;
        // Un bloqueo compartido entre instancias serializa la primera creacion. La BD garantiza unicidad.
        jdbc.queryForList("SELECT codigo FROM planes WHERE codigo='BASICO' FOR UPDATE");
        if(jdbc.queryForObject("SELECT COUNT(*) FROM usuarios WHERE rol='SUPERADMIN'",Long.class)>0)return;
        String correo=email.trim().toLowerCase(Locale.ROOT);
        if(!correo.contains("@") || password.length()<16 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)
            throw new IllegalStateException("Configura un correo y una contrasena de superadministracion entre 16 y 72 bytes");
        if(repo.usuarioPorEmail(correo).isPresent())
            throw new IllegalStateException("El correo de superadministracion ya pertenece a otra cuenta; no se cambian roles automaticamente");
        long id=repo.crearUsuario("Superadministrador UTS",correo,encoder.encode(password),"SUPERADMIN");
        var ahora=LocalDateTime.now();repo.guardarSuscripcion(id,"BASICO",ahora,ahora.plusYears(1));
        repo.auditar(id,"CREAR_SUPERADMIN","USUARIO",id);
    }
}
