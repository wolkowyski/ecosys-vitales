package ar.edu.utn.frre.vitales.residents;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** CUN "Alojar residente", alternative path 2.1–2.3: no beds, keep a way to contact them. */
@Entity
@Table(name = "waitlist_entry")
public class WaitlistEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "full_name")
    private String fullName;
    private String contact;
    private String notes;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "notified_at")
    private Instant notifiedAt;

    protected WaitlistEntry() {
    }

    public WaitlistEntry(String fullName, String contact, String notes, Instant createdAt) {
        this.fullName = fullName;
        this.contact = contact;
        this.notes = notes;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getFullName() { return fullName; }
    public String getContact() { return contact; }
    public String getNotes() { return notes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getNotifiedAt() { return notifiedAt; }
    public void setNotifiedAt(Instant at) { this.notifiedAt = at; }
}
