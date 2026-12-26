package ar.edu.utn.frre.vitales.users;

import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.security.CurrentUser;
import ar.edu.utn.frre.vitales.security.LoginThrottle;
import ar.edu.utn.frre.vitales.security.TokenService;
import ar.edu.utn.frre.vitales.security.TotpService;

/** Login in one or two steps (RNF 1.11), password change (RSW 2.1.3) and the second factor. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
    public record LoginResponse(String accessToken, boolean mfaRequired, String mfaToken) {}
    public record SecondStep(@NotBlank String mfaToken, @NotBlank String code) {}
    public record PasswordChange(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 100) String newPassword) {}
    public record Code(@NotBlank String code) {}
    public record Password(@NotBlank String password) {}
    public record Setup(String secret, String otpauthUri) {}
    public record Me(Long id, String username, String fullName, String email, String role, String roleLabel,
                     String area, List<String> permissions, List<String> chatChannels, boolean mustChangePassword,
                     boolean totpEnabled) {
        static Me of(AppUser u) {
            return new Me(u.getId(), u.getUsername(), u.getFullName(), u.getEmail(), u.getRole().name(),
                    u.getRole().label(), u.getArea(), u.getRole().permissions(), u.getRole().chatChannels(),
                    u.isMustChangePassword(), u.isTotpEnabled());
        }
    }

    private static final int FAILURES_PER_USER = 5;
    /** Many people can share the address of the residence. */
    private static final int FAILURES_PER_ADDRESS = 30;

    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final TotpService totp;
    private final LoginThrottle throttle;
    private final CurrentUser current;
    private final AuditService audit;
    /** Compared when the user does not exist, so the time of the answer does not tell which usernames are real. */
    private final String nobodysHash;

    public AuthController(AppUserRepository users, PasswordEncoder passwords, TokenService tokens, TotpService totp,
                          LoginThrottle throttle, CurrentUser current, AuditService audit) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.totp = totp;
        this.throttle = throttle;
        this.current = current;
        this.audit = audit;
        this.nobodysHash = passwords.encode("nobody");
    }

    @PostMapping("/login")
    @Transactional
    public LoginResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest request) {
        String username = body.username().trim().toLowerCase();
        String address = "address " + request.getRemoteAddr();
        String attempt = "password " + username + " from " + address;
        throttle.check(address, FAILURES_PER_ADDRESS);
        throttle.check(attempt, FAILURES_PER_USER);
        AppUser user = users.findByUsername(username).orElse(null);
        boolean right = passwords.matches(body.password(), user == null ? nobodysHash : user.getPasswordHash());
        if (user == null || !right || !user.isActive()) {
            throttle.failed(address);
            throttle.failed(attempt);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos");
        }
        throttle.succeeded(attempt);
        if (user.isTotpEnabled()) {
            return new LoginResponse(null, true, tokens.mfaToken(user));
        }
        audit.record(user.getId(), "login", "user", user.getId(), null);
        return new LoginResponse(tokens.accessToken(user), false, null);
    }

    @PostMapping("/login/2fa")
    @Transactional
    public LoginResponse secondStep(@Valid @RequestBody SecondStep body) {
        AppUser user = tokens.userOfMfaToken(body.mfaToken()).orElseThrow(() -> new ApiException(
                HttpStatus.UNAUTHORIZED, "El inicio de sesión venció: volvé a ingresar la contraseña"));
        // Only who knows the password gets here, so the limit is per user and changing the address does not help.
        String attempt = "code " + user.getId();
        throttle.check(attempt, FAILURES_PER_USER);
        if (!totp.verify(user.getTotpSecret(), body.code().trim())) {
            throttle.failed(attempt);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "El código no es correcto");
        }
        throttle.succeeded(attempt);
        audit.record(user.getId(), "login", "user", user.getId(), Map.of("second_factor", true));
        return new LoginResponse(tokens.accessToken(user), false, null);
    }

    @GetMapping("/me")
    public Me me() {
        return Me.of(current.get());
    }

    /** Closes every open session of the user; the one that asked goes on with the new token. */
    @PostMapping("/password")
    @Transactional
    public LoginResponse changePassword(@Valid @RequestBody PasswordChange body) {
        AppUser user = current.get();
        if (!passwords.matches(body.currentPassword(), user.getPasswordHash())) {
            throw ApiException.invalid("La contraseña actual no es correcta");
        }
        user.changePassword(passwords.encode(body.newPassword()), false);
        audit.record(user.getId(), "password_change", "user", user.getId(), null);
        return new LoginResponse(tokens.accessToken(user), false, null);
    }

    /** Step 1 of enabling the second factor: a new secret to scan with the authenticator app. */
    @PostMapping("/2fa/setup")
    @Transactional
    public Setup setup() {
        AppUser user = current.get();
        if (user.isTotpEnabled()) {
            throw ApiException.conflict("El segundo factor ya está activado");
        }
        String secret = totp.newSecret();
        user.setTotpSecret(secret);
        return new Setup(secret, totp.otpauthUri(secret, user.getUsername()));
    }

    /** Step 2: the first code proves the app was configured correctly. */
    @PostMapping("/2fa/enable")
    @Transactional
    public Me enable(@Valid @RequestBody Code body) {
        AppUser user = current.get();
        if (!totp.verify(user.getTotpSecret(), body.code().trim())) {
            throw ApiException.invalid("El código no es correcto: revisá que la hora del celular esté bien");
        }
        user.setTotpEnabled(true);
        audit.record(user.getId(), "2fa_enable", "user", user.getId(), null);
        return Me.of(user);
    }

    @PostMapping("/2fa/disable")
    @Transactional
    public Me disable(@Valid @RequestBody Password body) {
        AppUser user = current.get();
        if (!passwords.matches(body.password(), user.getPasswordHash())) {
            throw ApiException.invalid("La contraseña no es correcta");
        }
        user.setTotpEnabled(false);
        user.setTotpSecret(null);
        audit.record(user.getId(), "2fa_disable", "user", user.getId(), null);
        return Me.of(user);
    }
}
