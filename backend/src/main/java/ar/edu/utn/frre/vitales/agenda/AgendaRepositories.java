package ar.edu.utn.frre.vitales.agenda;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Activity;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Appointment;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Enrollment;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.EnrollmentId;

public final class AgendaRepositories {

    private AgendaRepositories() {
    }

    public interface Appointments extends JpaRepository<Appointment, Long> {
        /** From {@code from} up to, but not including, {@code to}. */
        @Query("select a from Appointment a where a.startsAt >= :from and a.startsAt < :to order by a.startsAt")
        List<Appointment> between(Instant from, Instant to);

        List<Appointment> findByResidentIdOrderByStartsAtDesc(Long residentId);

        @Query("""
                select count(a) from Appointment a
                where a.status = 'SCHEDULED' and a.startsAt >= :from and a.startsAt < :to""")
        long scheduledBetween(Instant from, Instant to);

        @Query("""
                select count(a) > 0 from Appointment a where a.residentId = :residentId
                and a.status = 'SCHEDULED' and a.startsAt > :from and a.startsAt < :to""")
        boolean residentBusy(Long residentId, Instant from, Instant to);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select a from Appointment a where a.id = :id")
        Optional<Appointment> lock(Long id);

        @Modifying
        @Query("""
                update Appointment a set a.status = 'CANCELLED', a.notes = :notes
                where a.residentId = :residentId and a.status = 'SCHEDULED' and a.startsAt > :now""")
        int cancelComing(Long residentId, Instant now, String notes);
    }

    public interface Activities extends JpaRepository<Activity, Long> {
        /** From {@code from} up to, but not including, {@code to}. */
        @Query("select a from Activity a where a.startsAt >= :from and a.startsAt < :to order by a.startsAt")
        List<Activity> between(Instant from, Instant to);

        /** Row lock: two enrolments cannot take the last place. */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select a from Activity a where a.id = :id")
        Optional<Activity> lock(Long id);
    }

    public interface Enrollments extends JpaRepository<Enrollment, EnrollmentId> {
        List<Enrollment> findByActivityIdIn(Collection<Long> activityIds);

        long countByActivityId(Long activityId);

        @Modifying
        @Query("""
                delete from Enrollment e where e.residentId = :residentId
                and e.activityId in (select a.id from Activity a where a.startsAt > :now)""")
        void leaveComing(Long residentId, Instant now);
    }
}
