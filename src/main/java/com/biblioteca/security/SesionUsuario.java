package com.biblioteca.security;

import org.springframework.security.core.userdetails.User;

// La version permite revocar incluso una sesion que estaba atendiendo otra peticion.
public final class SesionUsuario extends User {
    private final long version;
    public SesionUsuario(String email,String hash,String rol,boolean activo,long version) {
        super(email,hash,activo,true,true,true,User.withUsername(email).password(hash).roles(rol).build().getAuthorities());
        this.version=version;
    }
    public long version() { return version; }
}
