package ar.edu.utn.frre.vitales.users;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import ar.edu.utn.frre.vitales.security.Role;

/** A staff member with access to the system (RSW 2.1.2: usuario, contraseña, área y correo). */
@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String username;
    @Column(name = "full_name")
    private String fullName;
    private String email;
    private String area;
    @Enumerated(EnumType.STRING)
    private Role role;
    @Column(name = "password_hash")
    private String passwordHash;
    private boolean active = true;
    @Column(name = "must_change_password")
    private boolean mustChangePassword;
    @Column(name = "totp_secret")
    private String totpSecret;
    @Column(name = "totp_enabled")
    private boolean totpEnabled;
    @Column(name = "created_at")
    private Instant createdAt = Instant.now();

    protected AppUser() {
    }

    public AppUser(String username, String fullName, String email, Role role, String passwordHash) {
        this.username = username;
        this.fullName = fullName;
        this.email = email;
        this.role = role;
        this.area = role.area().name();
        this.passwordHash = passwordHash;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getArea() { return area; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; this.area = role.area().name(); }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public boolean isMustChangePassword() { return mustChangePassword; }
    public void setMustChangePassword(boolean value) { this.mustChangePassword = value; }
    public String getTotpSecret() { return totpSecret; }
    public void setTotpSecret(String totpSecret) { this.totpSecret = totpSecret; }
    public boolean isTotpEnabled() { return totpEnabled; }
    public void setTotpEnabled(boolean totpEnabled) { this.totpEnabled = totpEnabled; }
    public Instant getCreatedAt() { return createdAt; }

    public boolean can(String permission) {
        return role.can(permission);
    }
}
