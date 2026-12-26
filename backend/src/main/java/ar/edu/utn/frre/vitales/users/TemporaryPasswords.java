package ar.edu.utn.frre.vitales.users;

import java.security.SecureRandom;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import ar.edu.utn.frre.vitales.common.AppProperties;
import ar.edu.utn.frre.vitales.security.Role;

/** Random passwords to be changed at the first sign-in, and the one of the first account of a new installation. */
@Component
public class TemporaryPasswords implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TemporaryPasswords.class);

    private final AppProperties properties;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final SecureRandom random = new SecureRandom();

    public TemporaryPasswords(AppProperties properties, AppUserRepository users, PasswordEncoder encoder) {
        this.properties = properties;
        this.users = users;
        this.encoder = encoder;
    }

    public String next() {
        byte[] bytes = new byte[9];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Outside the demo nobody could come in to create the other accounts. */
    @Override
    public void run(ApplicationArguments args) {
        if (properties.demo() || users.count() > 0) {
            return;
        }
        String password = next();
        users.save(new AppUser("gerente", "Gerencia", null, Role.MANAGER, encoder.encode(password), true));
        log.info("First start: sign in as \"gerente\" with the temporary password {}", password);
    }
}
