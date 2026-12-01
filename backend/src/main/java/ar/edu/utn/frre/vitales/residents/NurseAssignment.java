package ar.edu.utn.frre.vitales.residents;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Association "Enfermero – Tiene a cargo – Residente" (CUS Asignar enfermero, RSW 1.2.2). */
@Entity
@Table(name = "nurse_assignment")
public class NurseAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "nurse_id")
    private Long nurseId;
    @Column(name = "resident_id")
    private Long residentId;
    private LocalDate since;

    protected NurseAssignment() {
    }

    public NurseAssignment(Long nurseId, Long residentId, LocalDate since) {
        this.nurseId = nurseId;
        this.residentId = residentId;
        this.since = since;
    }

    public Long getId() { return id; }
    public Long getNurseId() { return nurseId; }
    public Long getResidentId() { return residentId; }
    public LocalDate getSince() { return since; }
}
