package ar.edu.utn.frre.vitales.medical;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.ColumnTransformer;

/** Entities of the medical record ("FICHA MÉDICA" and "HOJA DE FICHA MÉDICA" in the domain model). */
public final class MedicalEntities {

    private MedicalEntities() {
    }

    @Entity(name = "MedicalRecord")
    @Table(name = "medical_record")
    public static class MedicalRecord {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @Column(name = "resident_id")
        private Long residentId;
        private int version = 1;
        @Column(name = "blood_type")
        private String bloodType;
        private String diagnoses;
        private String allergies;
        private String mobility;
        @Column(name = "clinical_summary")
        private String clinicalSummary;
        private String observations;
        @Column(columnDefinition = "jsonb")
        @ColumnTransformer(write = "?::jsonb")
        private String medications = "[]";
        @Column(name = "updated_at")
        private Instant updatedAt;
        @Column(name = "updated_by")
        private Long updatedBy;

        protected MedicalRecord() {
        }

        public MedicalRecord(Long residentId, Instant at, Long userId) {
            this.residentId = residentId;
            this.updatedAt = at;
            this.updatedBy = userId;
        }

        public Long getId() { return id; }
        public Long getResidentId() { return residentId; }
        public int getVersion() { return version; }
        public String getBloodType() { return bloodType; }
        public String getDiagnoses() { return diagnoses; }
        public String getAllergies() { return allergies; }
        public String getMobility() { return mobility; }
        public String getClinicalSummary() { return clinicalSummary; }
        public String getObservations() { return observations; }
        public String getMedications() { return medications; }
        public Instant getUpdatedAt() { return updatedAt; }
        public Long getUpdatedBy() { return updatedBy; }

        void apply(ClinicalData data, String medicationsJson, int newVersion, Instant at, Long userId) {
            this.bloodType = data.bloodType();
            this.diagnoses = data.diagnoses();
            this.allergies = data.allergies();
            this.mobility = data.mobility();
            this.clinicalSummary = data.clinicalSummary();
            this.observations = data.observations();
            this.medications = medicationsJson;
            this.version = newVersion;
            this.updatedAt = at;
            this.updatedBy = userId;
        }
    }

    @Entity(name = "MedicalRecordVersion")
    @Table(name = "medical_record_version")
    public static class MedicalRecordVersion {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @Column(name = "record_id")
        private Long recordId;
        private int version;
        @Column(columnDefinition = "jsonb")
        @ColumnTransformer(write = "?::jsonb")
        private String snapshot;
        @Column(name = "changed_by")
        private Long changedBy;
        @Column(name = "changed_at")
        private Instant changedAt;
        private String reason;

        protected MedicalRecordVersion() {
        }

        public MedicalRecordVersion(Long recordId, int version, String snapshot, Long changedBy, Instant changedAt,
                                    String reason) {
            this.recordId = recordId;
            this.version = version;
            this.snapshot = snapshot;
            this.changedBy = changedBy;
            this.changedAt = changedAt;
            this.reason = reason;
        }

        public Long getId() { return id; }
        public Long getRecordId() { return recordId; }
        public int getVersion() { return version; }
        public String getSnapshot() { return snapshot; }
        public Long getChangedBy() { return changedBy; }
        public Instant getChangedAt() { return changedAt; }
        public String getReason() { return reason; }
    }

    @Entity(name = "ChangeRequest")
    @Table(name = "clinical_change_request")
    public static class ChangeRequest {
        public enum Status { PENDING, APPROVED, REJECTED }

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @Column(name = "record_id")
        private Long recordId;
        @Column(name = "base_version")
        private int baseVersion;
        @Column(columnDefinition = "jsonb")
        @ColumnTransformer(write = "?::jsonb")
        private String proposed;
        private String reason;
        @Enumerated(EnumType.STRING)
        private Status status = Status.PENDING;
        @Column(name = "requested_by")
        private Long requestedBy;
        @Column(name = "requested_at")
        private Instant requestedAt;
        @Column(name = "decided_by")
        private Long decidedBy;
        @Column(name = "decided_at")
        private Instant decidedAt;
        @Column(name = "decision_note")
        private String decisionNote;

        protected ChangeRequest() {
        }

        public ChangeRequest(Long recordId, int baseVersion, String proposed, String reason, Long requestedBy,
                             Instant requestedAt) {
            this.recordId = recordId;
            this.baseVersion = baseVersion;
            this.proposed = proposed;
            this.reason = reason;
            this.requestedBy = requestedBy;
            this.requestedAt = requestedAt;
        }

        public Long getId() { return id; }
        public Long getRecordId() { return recordId; }
        public int getBaseVersion() { return baseVersion; }
        public String getProposed() { return proposed; }
        public String getReason() { return reason; }
        public Status getStatus() { return status; }
        public Long getRequestedBy() { return requestedBy; }
        public Instant getRequestedAt() { return requestedAt; }
        public Long getDecidedBy() { return decidedBy; }
        public Instant getDecidedAt() { return decidedAt; }
        public String getDecisionNote() { return decisionNote; }

        void decide(Status status, Long userId, Instant at, String note) {
            this.status = status;
            this.decidedBy = userId;
            this.decidedAt = at;
            this.decisionNote = note;
        }
    }

    @Entity(name = "CareNote")
    @Table(name = "care_note")
    public static class CareNote {
        public enum Kind { CONTROL, TREATMENT, MEDICATION, INCIDENT }

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @Column(name = "record_id")
        private Long recordId;
        private Instant at;
        @Enumerated(EnumType.STRING)
        private Kind kind;
        private String description;
        private Integer systolic;
        private Integer diastolic;
        @Column(name = "heart_rate")
        private Integer heartRate;
        private BigDecimal temperature;
        @Column(name = "author_id")
        private Long authorId;

        protected CareNote() {
        }

        public CareNote(Long recordId, Instant at, Kind kind, String description, Integer systolic, Integer diastolic,
                        Integer heartRate, BigDecimal temperature, Long authorId) {
            this.recordId = recordId;
            this.at = at;
            this.kind = kind;
            this.description = description;
            this.systolic = systolic;
            this.diastolic = diastolic;
            this.heartRate = heartRate;
            this.temperature = temperature;
            this.authorId = authorId;
        }

        public Long getId() { return id; }
        public Long getRecordId() { return recordId; }
        public Instant getAt() { return at; }
        public Kind getKind() { return kind; }
        public String getDescription() { return description; }
        public Integer getSystolic() { return systolic; }
        public Integer getDiastolic() { return diastolic; }
        public Integer getHeartRate() { return heartRate; }
        public BigDecimal getTemperature() { return temperature; }
        public Long getAuthorId() { return authorId; }
    }
}
