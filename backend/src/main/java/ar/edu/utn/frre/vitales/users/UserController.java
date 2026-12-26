package ar.edu.utn.frre.vitales.users;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditLogRepository;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.common.Checks;
import ar.edu.utn.frre.vitales.notifications.NotificationService;
import ar.edu.utn.frre.vitales.security.CurrentUser;
import ar.edu.utn.frre.vitales.security.Role;

/** RU6 (RSW 2.1.2, 1.6.4, 1.6.6, 1.6.7): user accounts by area and the audit log. */
@RestController
@RequestMapping("/api")
public class UserController {

    public record UserOut(Long id, String username, String fullName, String email, String role, String roleLabel,
                         String area, boolean active, boolean mustChangePassword, boolean totpEnabled, Instant createdAt) {
        static UserOut of(AppUser u) {
            return new UserOut(u.getId(), u.getUsername(), u.getFullName(), u.getEmail(), u.getRole().name(),
                    u.getRole().label(), u.getArea(), u.isActive(), u.isMustChangePassword(), u.isTotpEnabled(),
                    u.getCreatedAt());
        }
    }
    public record NewUser(@NotBlank @Pattern(regexp = "[a-z0-9._-]{3,50}",
            message = "va en minúsculas, con al menos 3 letras, números, puntos o guiones") String username,
                          @NotBlank @Size(max = 120) String fullName,
                          @Email @Size(max = 120) String email, @NotNull Role role,
                          @NotBlank @Size(min = 8, max = 100) String password) {}
    public record UserUpdate(@Size(max = 120) @Pattern(regexp = Checks.HAS_TEXT, message = Checks.HAS_TEXT_MESSAGE)
                             String fullName, @Email @Size(max = 120) String email, Role role, Boolean active) {}
    public record TemporaryPassword(String temporaryPassword) {}
    public record AuditOut(Long id, Instant at, String user, String action, String entity, Long entityId, String detail) {}
    public record RoleOut(String role, String label, String area, List<String> permissions) {}

    private final AppUserRepository users;
    private final AuditLogRepository auditLog;
    private final PasswordEncoder passwords;
    private final UserNames names;
    private final CurrentUser current;
    private final AuditService audit;
    private final NotificationService notifications;
    private final SecureRandom random = new SecureRandom();

    public UserController(AppUserRepository users, AuditLogRepository auditLog, PasswordEncoder passwords,
                          UserNames names, CurrentUser current, AuditService audit, NotificationService notifications) {
        this.users = users;
        this.auditLog = auditLog;
        this.passwords = passwords;
        this.names = names;
        this.current = current;
        this.audit = audit;
        this.notifications = notifications;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('users.manage')")
    public List<UserOut> list() {
        return users.findAllByOrderByFullNameAsc().stream().map(UserOut::of).toList();
    }

    @GetMapping("/roles")
    public List<RoleOut> roles() {
        return Arrays.stream(Role.values())
                .map(r -> new RoleOut(r.name(), r.label(), r.area().name(), r.permissions())).toList();
    }

    @PostMapping("/users")
    @PreAuthorize("hasAuthority('users.manage')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public UserOut create(@Valid @RequestBody NewUser body) {
        AppUser actor = current.get();
        if (body.role() == Role.MANAGER && actor.getRole() != Role.MANAGER) {
            throw ApiException.forbidden("Solo el gerente puede crear otra cuenta de gerente");
        }
        if (users.existsByUsername(body.username())) {
            throw ApiException.conflict("Ya existe un usuario con ese nombre");
        }
        AppUser user = new AppUser(body.username(), body.fullName(), body.email(), body.role(),
                passwords.encode(body.password()), true);
        users.save(user);
        audit.record(actor.getId(), "create", "user", user.getId(),
                Map.of("username", user.getUsername(), "role", user.getRole().name()));
        // RSW 1.6.6: the new user is told the account exists (the password is given in person).
        notifications.toUser(user.getId(), "account", "Bienvenido/a a EcoSys Vitales",
                "Tu cuenta fue creada por " + actor.getFullName() + ". Cambiá la contraseña temporal desde Mi cuenta.",
                "/mi-cuenta");
        return UserOut.of(user);
    }

    @PatchMapping("/users/{id}")
    @PreAuthorize("hasAuthority('users.manage')")
    @Transactional
    public UserOut update(@PathVariable Long id, @Valid @RequestBody UserUpdate body) {
        AppUser actor = current.get();
        AppUser user = users.findById(id).orElseThrow(() -> ApiException.notFound("Usuario"));
        if ((body.role() == Role.MANAGER || user.getRole() == Role.MANAGER) && actor.getRole() != Role.MANAGER) {
            throw ApiException.forbidden("Solo el gerente puede modificar cuentas de gerente");
        }
        if (user.getId().equals(actor.getId())) {
            if (Boolean.FALSE.equals(body.active())) {
                throw ApiException.conflict("No podés desactivar tu propia cuenta");
            }
            if (body.role() != null && body.role() != user.getRole()) {
                throw ApiException.conflict("No podés cambiar tu propio rol");
            }
        }
        Map<String, Object> changes = new LinkedHashMap<>();
        if (body.fullName() != null) { changes.put("fullName", body.fullName()); user.setFullName(body.fullName()); }
        if (body.email() != null) { changes.put("email", body.email()); user.setEmail(body.email()); }
        if (body.role() != null) { changes.put("role", body.role().name()); user.setRole(body.role()); }
        if (body.active() != null) { changes.put("active", body.active()); user.setActive(body.active()); }
        audit.record(actor.getId(), "update", "user", user.getId(), changes);
        return UserOut.of(user);
    }

    /** RSW 2.1.3: restore a forgotten password with a temporary one. */
    @PostMapping("/users/{id}/reset-password")
    @PreAuthorize("hasAuthority('users.manage')")
    @Transactional
    public TemporaryPassword resetPassword(@PathVariable Long id) {
        AppUser actor = current.get();
        AppUser user = users.findById(id).orElseThrow(() -> ApiException.notFound("Usuario"));
        if (user.getRole() == Role.MANAGER && actor.getRole() != Role.MANAGER) {
            throw ApiException.forbidden("Solo el gerente puede blanquear cuentas de gerente");
        }
        byte[] bytes = new byte[9];
        random.nextBytes(bytes);
        String temporary = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        user.changePassword(passwords.encode(temporary), true);
        user.setTotpEnabled(false);
        user.setTotpSecret(null);
        audit.record(actor.getId(), "password_reset", "user", user.getId(), null);
        return new TemporaryPassword(temporary);
    }

    @GetMapping("/audit")
    @PreAuthorize("hasAuthority('audit.read')")
    public Map<String, Object> auditLog(@RequestParam(required = false) String entity,
                                        @RequestParam(required = false) Long entityId,
                                        @RequestParam(required = false) Long userId,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "50") int size) {
        var result = auditLog.search(entity, entityId, userId, PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 200)));
        Map<Long, String> userNames = names.all();
        List<AuditOut> items = result.getContent().stream().map(a -> new AuditOut(a.getId(), a.getAt(),
                userNames.get(a.getUserId()), a.getAction(), a.getEntity(), a.getEntityId(), a.getDetail())).toList();
        return Map.of("items", items, "total", result.getTotalElements());
    }
}
