package ar.edu.utn.frre.vitales.notifications;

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

/** A notice shown in the app, for one user or for everyone with a role. */
@Entity
@Table(name = "notification")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "user_id")
    private Long userId;
    @Enumerated(EnumType.STRING)
    private Role role;
    private String kind;
    private String title;
    private String body;
    private String link;
    @Column(name = "dedupe_key")
    private String dedupeKey;

    protected Notification() {
    }

    public Notification(Instant createdAt, Long userId, Role role, String kind, String title, String body,
                        String link, String dedupeKey) {
        this.createdAt = createdAt;
        this.userId = userId;
        this.role = role;
        this.kind = kind;
        this.title = title;
        this.body = body;
        this.link = link;
        this.dedupeKey = dedupeKey;
    }

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public Long getUserId() { return userId; }
    public Role getRole() { return role; }
    public String getKind() { return kind; }
    public String getTitle() { return title; }
    public String getBody() { return body; }
    public String getLink() { return link; }
    public String getDedupeKey() { return dedupeKey; }
}
