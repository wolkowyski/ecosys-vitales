package ar.edu.utn.frre.vitales.security;

import java.util.Optional;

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

    /** Who a token belongs to, unless the account was disabled or its sessions were closed after it was issued. */
    public Optional<AppUser> of(Jwt token) {
        Long version = token.getClaim(TokenService.SESSION);
        return users.findById(Long.valueOf(token.getSubject()))
                .filter(user -> user.isActive() && version != null && version == user.getSessionVersion());
    }

    /** SecurityConfig already checked the token; this reads the user again, inside the transaction that may change it. */
    public AppUser get() {
        Jwt token = (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return of(token).orElseThrow(() -> ApiException.forbidden("Tu sesión se cerró"));
    }

    public Long id() {
        return get().getId();
    }
}
