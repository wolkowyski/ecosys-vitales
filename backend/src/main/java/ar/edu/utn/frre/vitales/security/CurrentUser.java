package ar.edu.utn.frre.vitales.security;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.users.AppUser;
import ar.edu.utn.frre.vitales.users.AppUserRepository;

/** The staff member behind the current request. */
@Component
public class CurrentUser {

    private final AppUserRepository users;

    public CurrentUser(AppUserRepository users) {
        this.users = users;
    }

    public AppUser get() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (!(principal instanceof Jwt jwt)) {
            throw ApiException.forbidden("Sesión inválida");
        }
        AppUser user = users.findById(Long.valueOf(jwt.getSubject()))
                .orElseThrow(() -> ApiException.forbidden("Sesión inválida"));
        if (!user.isActive()) {
            throw ApiException.forbidden("Tu usuario está desactivado");
        }
        return user;
    }

    public Long id() {
        return get().getId();
    }
}
