package ar.edu.utn.frre.vitales.residents;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Repositories of the residents module. */
public final class ResidentRepositories {

    private ResidentRepositories() {
    }

    public interface Residents extends JpaRepository<Resident, Long> {
        boolean existsByDni(String dni);

        List<Resident> findByStatusInOrderByLastNameAscFirstNameAsc(Collection<Resident.Status> statuses);

        List<Resident> findByIdInOrderByLastNameAscFirstNameAsc(Collection<Long> ids);

        @Query("select count(r) from Resident r where r.room.id = :roomId and r.status <> 'DISCHARGED'")
        long occupiedBeds(Long roomId);
    }

    public interface Rooms extends JpaRepository<Room, Long> {
        List<Room> findAllByOrderByNumberAsc();
    }

    public interface Physicians extends JpaRepository<Physician, Long> {
        List<Physician> findAllByOrderByFullNameAsc();
    }

    public interface Waitlist extends JpaRepository<WaitlistEntry, Long> {
        List<WaitlistEntry> findByNotifiedAtIsNullOrderByCreatedAtAsc();
        List<WaitlistEntry> findAllByOrderByCreatedAtDesc();
    }

    public interface Assignments extends JpaRepository<NurseAssignment, Long> {
        boolean existsByNurseIdAndResidentId(Long nurseId, Long residentId);

        List<NurseAssignment> findByNurseId(Long nurseId);

        List<NurseAssignment> findByResidentId(Long residentId);

        Optional<NurseAssignment> findByNurseIdAndResidentId(Long nurseId, Long residentId);
    }
}
