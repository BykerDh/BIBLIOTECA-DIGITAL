package com.biblioteca.security;

import com.biblioteca.repository.BibliotecaRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
public class SeguridadConfig {
    @Bean
    SecurityFilterChain filtros(HttpSecurity http,org.springframework.jdbc.core.JdbcTemplate jdbc) throws Exception {
        http.authorizeHttpRequests(a -> a
                .requestMatchers("/css/**","/images/**","/js/interfaz.js","/login","/registrarse","/error","/actuator/health/**").permitAll()
                .requestMatchers("/superadmin/**").hasRole("SUPERADMIN")
                .requestMatchers("/admin/**").hasAnyRole("ADMIN","SUPERADMIN")
                .anyRequest().authenticated())
            .addFilterAfter(new CuentaVigenteFilter(jdbc),org.springframework.security.web.authentication.AnonymousAuthenticationFilter.class)
            .formLogin(f -> f.loginPage("/login").successHandler((request,response,auth) -> {
                boolean superior=auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_SUPERADMIN"));
                response.sendRedirect(request.getContextPath()+(superior?"/superadmin":"/"));
            }).permitAll())
            .logout(l -> l.logoutSuccessUrl("/login?salio"))
            .headers(h -> h.frameOptions(f -> f.sameOrigin()));
        return http.build();
    }

    @Bean PasswordEncoder codificador() { return new BCryptPasswordEncoder(); }

    @Bean UserDetailsService usuarios(BibliotecaRepository repo,org.springframework.jdbc.core.JdbcTemplate jdbc) {
        return email -> repo.usuarioPorEmail(email.toLowerCase())
                .map(u -> new SesionUsuario(u.email(),u.passwordHash(),u.rol(),u.activo(),
                        jdbc.queryForObject("SELECT version_seguridad FROM usuarios WHERE id=?",Long.class,u.id())))
                .orElseThrow(() -> new org.springframework.security.core.userdetails.UsernameNotFoundException("Usuario no encontrado"));
    }
}
