package ar.edu.utn.frre.vitales.users;

import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

/** Looks up display names of staff members for API responses. */
@Component
public class UserNames {

    private final AppUserRepository users;

    public UserNames(AppUserRepository users) {
        this.users = users;
    }

    public Map<Long, String> all() {
        Map<Long, String> names = new HashMap<>();
        users.findAll().forEach(u -> names.put(u.getId(), u.getFullName()));
        return names;
    }

    public String of(Long id) {
        return id == null ? null : users.findById(id).map(AppUser::getFullName).orElse(null);
    }
}
