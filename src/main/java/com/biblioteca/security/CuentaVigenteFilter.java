package com.biblioteca.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public final class CuentaVigenteFilter extends OncePerRequestFilter {
    private final JdbcTemplate jdbc;
    public CuentaVigenteFilter(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    private record Estado(boolean activo,String rol,long version) {}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws ServletException,IOException {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth!=null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            var estados=jdbc.query("SELECT activo,rol,version_seguridad FROM usuarios WHERE email=?",
                    (r,n)->new Estado(r.getBoolean(1),r.getString(2),r.getLong(3)),auth.getName());
            boolean valida=estados.size()==1 && estados.getFirst().activo()
                    && auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_"+estados.getFirst().rol()));
            if(valida && auth.getPrincipal() instanceof SesionUsuario sesion)
                valida=sesion.version()==estados.getFirst().version();
            if(!valida) {
                var sesion=request.getSession(false);if(sesion!=null)sesion.invalidate();
                SecurityContextHolder.clearContext();
                response.sendRedirect(request.getContextPath()+"/login?sesionRevocada");return;
            }
        }
        chain.doFilter(request,response);
    }
}
