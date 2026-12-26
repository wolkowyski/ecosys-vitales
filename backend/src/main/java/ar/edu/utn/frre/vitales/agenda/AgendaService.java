package ar.edu.utn.frre.vitales.agenda;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Activity;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Appointment;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Enrollment;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.EnrollmentId;
import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.users.AppUser;

/** Rules of the agenda: appointments that do not overlap and activities with a limited number of places. */
@Service
public class AgendaService {

    private final AgendaRepositories.Appointments appointments;
    private final AgendaRepositories.Activities activities;
    private final AgendaRepositories.Enrollments enrollments;
    private final ResidentRepositories.Residents residents;
    private final ResidentRepositories.Physicians physicians;
    private final AuditService audit;
    private final Clock clock;

    public AgendaService(AgendaRepositories.Appointments appointments, AgendaRepositories.Activities activities,
                         AgendaRepositories.Enrollments enrollments, ResidentRepositories.Residents residents,
                         ResidentRepositories.Physicians physicians, AuditService audit, Clock clock) {
        this.appointments = appointments;
        this.activities = activities;
        this.enrollments = enrollments;
        this.residents = residents;
        this.physicians = physicians;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public Appointment schedule(AppUser user, Long residentId, Long physicianId, Instant startsAt, String reason) {
        // Locked: two people cannot book the same hour for the same resident.
        Resident r = residents.lock(residentId).orElseThrow(() -> ApiException.notFound("Residente"));
        if (r.getStatus() == Resident.Status.DISCHARGED) {
            throw ApiException.conflict("El residente está dado de baja");
        }
        if (physicianId != null && !physicians.existsById(physicianId)) {
            throw ApiException.notFound("Médico");
        }
        // A resident cannot have two appointments within the same hour.
        if (appointments.residentBusy(residentId, startsAt.minusSeconds(3599), startsAt.plusSeconds(3599))) {
            throw ApiException.conflict(r.fullName() + " ya tiene un turno cerca de ese horario");
        }
        Appointment a = appointments.save(new Appointment(residentId, physicianId, startsAt, reason, user.getId()));
        audit.record(user.getId(), "create", "appointment", a.getId(), Map.of("resident_id", residentId,
                "starts_at", startsAt.toString()));
        return a;
    }

    @Transactional
    public Appointment close(AppUser user, Long id, Appointment.Status status, String notes) {
        if (status == Appointment.Status.SCHEDULED) {
            throw ApiException.invalid("Indicá si el turno se realizó o no");
        }
        Appointment a = appointments.lock(id).orElseThrow(() -> ApiException.notFound("Turno"));
        if (a.getStatus() != Appointment.Status.SCHEDULED) {
            throw ApiException.conflict("El turno ya estaba cerrado");
        }
        a.close(status, notes);
        audit.record(user.getId(), "close", "appointment", id, Map.of("status", status));
        return a;
    }

    @Transactional
    public Activity plan(AppUser user, Activity activity) {
        activities.save(activity);
        audit.record(user.getId(), "create", "activity", activity.getId(), Map.of("title", activity.getTitle()));
        return activity;
    }

    @Transactional
    public Activity enroll(AppUser user, Long id, Long residentId) {
        Activity a = activities.lock(id).orElseThrow(() -> ApiException.notFound("Actividad"));
        Resident r = residents.findById(residentId).orElseThrow(() -> ApiException.notFound("Residente"));
        if (r.getStatus() != Resident.Status.ACTIVE) {
            throw ApiException.conflict("Solo se inscriben residentes activos");
        }
        if (a.getStartsAt().isBefore(clock.instant())) {
            throw ApiException.conflict("La actividad ya pasó");
        }
        if (enrollments.existsById(new EnrollmentId(id, residentId))) {
            throw ApiException.conflict(r.fullName() + " ya está inscripto/a");
        }
        if (enrollments.countByActivityId(id) >= a.getCapacity()) {
            throw ApiException.conflict("No quedan lugares en la actividad");
        }
        enrollments.save(new Enrollment(id, residentId));
        audit.record(user.getId(), "enroll", "activity", id, Map.of("resident_id", residentId));
        return a;
    }

    @Transactional
    public Activity unenroll(AppUser user, Long id, Long residentId) {
        Activity a = activities.findById(id).orElseThrow(() -> ApiException.notFound("Actividad"));
        enrollments.deleteById(new EnrollmentId(id, residentId));
        audit.record(user.getId(), "unenroll", "activity", id, Map.of("resident_id", residentId));
        return a;
    }

    /** The resident leaves: cancels the coming appointments (returns how many) and frees the places in activities. */
    @Transactional
    public int release(Long residentId) {
        enrollments.leaveComing(residentId, clock.instant());
        return appointments.cancelComing(residentId, clock.instant(), "Egresó de la residencia");
    }
}
