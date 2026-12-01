package ar.edu.utn.frre.vitales.medical;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import ar.edu.utn.frre.vitales.medical.MedicalEntities.CareNote;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.ChangeRequest;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.MedicalRecord;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.MedicalRecordVersion;

public final class MedicalRepositories {

    private MedicalRepositories() {
    }

    public interface Records extends JpaRepository<MedicalRecord, Long> {
        Optional<MedicalRecord> findByResidentId(Long residentId);

        /** Row lock: two edits of the same record are serialized. */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select r from MedicalRecord r where r.residentId = :residentId")
        Optional<MedicalRecord> lockByResidentId(Long residentId);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select r from MedicalRecord r where r.id = :id")
        Optional<MedicalRecord> lockById(Long id);
    }

    public interface Versions extends JpaRepository<MedicalRecordVersion, Long> {
        List<MedicalRecordVersion> findByRecordIdOrderByVersionDesc(Long recordId);

        Optional<MedicalRecordVersion> findByRecordIdAndVersion(Long recordId, int version);
    }

    public interface ChangeRequests extends JpaRepository<ChangeRequest, Long> {
        List<ChangeRequest> findByStatusOrderByRequestedAtAsc(ChangeRequest.Status status);

        List<ChangeRequest> findByRecordIdOrderByRequestedAtDesc(Long recordId);

        long countByStatus(ChangeRequest.Status status);
    }

    public interface CareNotes extends JpaRepository<CareNote, Long> {
        List<CareNote> findTop50ByRecordIdOrderByAtDesc(Long recordId);

        long countByAuthorIdAndAtAfter(Long authorId, java.time.Instant after);
    }
}
