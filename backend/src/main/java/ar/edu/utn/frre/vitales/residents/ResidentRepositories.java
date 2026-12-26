package ar.edu.utn.frre.vitales.residents;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import ar.edu.utn.frre.vitales.common.CountById;

/** Repositories of the residents module. */
public final class ResidentRepositories {

    private ResidentRepositories() {
    }

    public interface Residents extends JpaRepository<Resident, Long> {
        boolean existsByDni(String dni);

        List<Resident> findByStatusInOrderByLastNameAscFirstNameAsc(Collection<Resident.Status> statuses);

        long countByStatus(Resident.Status status);

        @Query("select count(r) from Resident r where r.room.id = :roomId and r.status <> 'DISCHARGED'")
        long occupiedBeds(Long roomId);

        /** Row lock: everything that depends on the state of a resident (stay, diet, appointments) goes one at a time. */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select r from Resident r where r.id = :id")
        Optional<Resident> lock(Long id);
    }

    public interface Rooms extends JpaRepository<Room, Long> {
        List<Room> findAllByOrderByNumberAsc();

        /** Row lock: two people cannot take the last bed at the same time. */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select r from Room r where r.id = :id")
        Optional<Room> lock(Long id);
    }

    public interface Physicians extends JpaRepository<Physician, Long> {
        List<Physician> findAllByOrderByFullNameAsc();
    }

    public interface Waitlist extends JpaRepository<WaitlistEntry, Long> {
        long countByNotifiedAtIsNull();

        List<WaitlistEntry> findAllByOrderByCreatedAtDesc();
    }

    public interface Assignments extends JpaRepository<NurseAssignment, Long> {
        boolean existsByNurseIdAndResidentId(Long nurseId, Long residentId);

        List<NurseAssignment> findByNurseId(Long nurseId);

        List<NurseAssignment> findByResidentIdIn(Collection<Long> residentIds);

        Optional<NurseAssignment> findByNurseIdAndResidentId(Long nurseId, Long residentId);

        /** How many people living in the residence each nurse takes care of. */
        @Query("""
                select a.nurseId as id, count(a) as total from NurseAssignment a join Resident r on r.id = a.residentId
                where r.status <> 'DISCHARGED' group by a.nurseId""")
        List<CountById> residentsByNurse();
    }
}
