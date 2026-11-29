package com.biblioteca.security;

import com.biblioteca.domain.Models.Usuario;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class AccesoActual {
    private final JdbcTemplate jdbc;
    public AccesoActual(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public Usuario administrador() {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth==null || !auth.isAuthenticated())throw new AccessDeniedException("Acceso administrativo requerido");
        var cuentas=jdbc.query("SELECT id,nombre,email,rol,activo FROM usuarios WHERE email=? FOR UPDATE",
                (r,n)->new Usuario(r.getLong(1),r.getString(2),r.getString(3),"",r.getString(4),r.getBoolean(5)),auth.getName());
        var u=cuentas.stream().findFirst().orElseThrow(()->new AccessDeniedException("Cuenta no disponible"));
        if(!u.activo() || !(u.rol().equals("ADMIN") || u.rol().equals("SUPERADMIN")))
            throw new AccessDeniedException("La cuenta no tiene permisos administrativos");
        return u;
    }
    public Usuario superadministrador() {
        var u=administrador();
        if(!u.rol().equals("SUPERADMIN"))throw new AccessDeniedException("Accion exclusiva del superadministrador");
        return u;
    }
}
