package ar.edu.utn.frre.vitales.agenda;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** "AGENDA", "TURNO" and "ACTIVIDAD RECREATIVA" of the domain model. */
public final class AgendaEntities {

    private AgendaEntities() {
    }

    @Entity(name = "Appointment")
    @Table(name = "appointment")
    public static class Appointment {
        public enum Status { SCHEDULED, DONE, CANCELLED }

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @Column(name = "resident_id")
        private Long residentId;
        @Column(name = "physician_id")
        private Long physicianId;
        @Column(name = "starts_at")
        private Instant startsAt;
        private String reason;
        @Enumerated(EnumType.STRING)
        private Status status = Status.SCHEDULED;
        private String notes;
        @Column(name = "created_by")
        private Long createdBy;

        protected Appointment() {
        }

        public Appointment(Long residentId, Long physicianId, Instant startsAt, String reason, Long createdBy) {
            this.residentId = residentId;
            this.physicianId = physicianId;
            this.startsAt = startsAt;
            this.reason = reason;
            this.createdBy = createdBy;
        }

        public Long getId() { return id; }
        public Long getResidentId() { return residentId; }
        public Long getPhysicianId() { return physicianId; }
        public Instant getStartsAt() { return startsAt; }
        public String getReason() { return reason; }
        public Status getStatus() { return status; }
        public void setStatus(Status status) { this.status = status; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
        public Long getCreatedBy() { return createdBy; }
    }

    @Entity(name = "Activity")
    @Table(name = "activity")
    public static class Activity {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        private String title;
        private String description;
        @Column(name = "starts_at")
        private Instant startsAt;
        private String place;
        private int capacity;
        @Column(name = "created_by")
        private Long createdBy;

        protected Activity() {
        }

        public Activity(String title, String description, Instant startsAt, String place, int capacity, Long createdBy) {
            this.title = title;
            this.description = description;
            this.startsAt = startsAt;
            this.place = place;
            this.capacity = capacity;
            this.createdBy = createdBy;
        }

        public Long getId() { return id; }
        public String getTitle() { return title; }
        public String getDescription() { return description; }
        public Instant getStartsAt() { return startsAt; }
        public String getPlace() { return place; }
        public int getCapacity() { return capacity; }
        public Long getCreatedBy() { return createdBy; }
    }

    public static class EnrollmentId implements Serializable {
        private Long activityId;
        private Long residentId;

        public EnrollmentId() {
        }

        public EnrollmentId(Long activityId, Long residentId) {
            this.activityId = activityId;
            this.residentId = residentId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof EnrollmentId e && Objects.equals(activityId, e.activityId)
                    && Objects.equals(residentId, e.residentId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(activityId, residentId);
        }
    }

    @Entity(name = "Enrollment")
    @Table(name = "activity_enrollment")
    @IdClass(EnrollmentId.class)
    public static class Enrollment {
        @Id
        @Column(name = "activity_id")
        private Long activityId;
        @Id
        @Column(name = "resident_id")
        private Long residentId;

        protected Enrollment() {
        }

        public Enrollment(Long activityId, Long residentId) {
            this.activityId = activityId;
            this.residentId = residentId;
        }

        public Long getActivityId() { return activityId; }
        public Long getResidentId() { return residentId; }
    }
}
