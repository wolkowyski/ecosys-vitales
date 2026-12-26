package ar.edu.utn.frre.vitales.medical;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import ar.edu.utn.frre.vitales.common.CountById;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.CareNote;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.ChangeRequest;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.MedicalRecord;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.MedicalRecordVersion;
import ar.edu.utn.frre.vitales.residents.Resident;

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
        List<MedicalRecordVersion> findByRecordIdOrderByVersion(Long recordId);

        Optional<MedicalRecordVersion> findByRecordIdAndVersion(Long recordId, int version);
    }

    /** A request with the version of the record it was made on, which is what its author was looking at. */
    public interface RequestView {
        ChangeRequest getRequest();

        String getBase();

        Resident getResident();
    }

    public interface ChangeRequests extends JpaRepository<ChangeRequest, Long> {
        /** The requests with one status, of every record or of a single one. */
        @Query("""
                select q as request, v.snapshot as base, r as resident
                from ChangeRequest q join MedicalRecord m on m.id = q.recordId
                join MedicalRecordVersion v on v.recordId = q.recordId and v.version = q.baseVersion
                join Resident r on r.id = m.residentId
                where q.status = :status and (:recordId is null or q.recordId = :recordId)
                order by q.requestedAt""")
        List<RequestView> find(ChangeRequest.Status status, Long recordId);

        long countByStatus(ChangeRequest.Status status);

        /** Row lock: a request is approved or rejected, never both. */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select q from ChangeRequest q where q.id = :id")
        Optional<ChangeRequest> lock(Long id);
    }

    public interface CareNotes extends JpaRepository<CareNote, Long> {
        List<CareNote> findTop50ByRecordIdOrderByAtDesc(Long recordId);

        @Query("""
                select n.authorId as id, count(n) as total from CareNote n
                where n.at >= :from and n.at < :to group by n.authorId""")
        List<CountById> notesByAuthor(Instant from, Instant to);
    }
}
