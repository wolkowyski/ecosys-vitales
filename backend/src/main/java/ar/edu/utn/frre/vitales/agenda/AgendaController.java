package ar.edu.utn.frre.vitales.agenda;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.persistence.LockModeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Activity;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Appointment;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Enrollment;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.EnrollmentId;
import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AppProperties;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.residents.ClinicalAccess;
import ar.edu.utn.frre.vitales.residents.Physician;
import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.security.CurrentUser;
import ar.edu.utn.frre.vitales.users.AppUser;
import ar.edu.utn.frre.vitales.users.UserNames;

/**
 * Agenda: medical appointments (CUS "Programar turno", "Programar turno con médico de cabecera",
 * "Consultar turnos") and recreational activities (CUN/CUS "Planificar act. recreativa",
 * "Inscribir residente en act. recreativa").
 */
@RestController
@RequestMapping("/api")
public class AgendaController {

    public interface Appointments extends JpaRepository<Appointment, Long> {
        List<Appointment> findByStartsAtBetweenOrderByStartsAtAsc(Instant from, Instant to);

        List<Appointment> findByResidentIdOrderByStartsAtDesc(Long residentId);

        @Query("select count(a) > 0 from Appointment a where a.residentId = :residentId "
                + "and a.status = 'SCHEDULED' and a.startsAt > :from and a.startsAt < :to")
        boolean residentBusy(Long residentId, Instant from, Instant to);
    }

    public interface Activities extends JpaRepository<Activity, Long> {
        List<Activity> findByStartsAtBetweenOrderByStartsAtAsc(Instant from, Instant to);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select a from Activity a where a.id = :id")
        java.util.Optional<Activity> lock(Long id);
    }

    public interface Enrollments extends JpaRepository<Enrollment, EnrollmentId> {
        List<Enrollment> findByActivityId(Long activityId);

        long countByActivityId(Long activityId);
    }

    public record AppointmentIn(@NotNull Long residentId, Long physicianId, @NotNull @Future Instant startsAt,
                                @NotBlank String reason) {}
    public record AppointmentOut(Long id, Long residentId, String resident, String room, String physician,
                                 Instant startsAt, String reason, String status, String notes, String createdBy) {}
    public record Close(@NotNull Appointment.Status status, String notes) {}
    public record ActivityIn(@NotBlank String title, String description, @NotNull @Future Instant startsAt,
                             @NotBlank String place, @Min(1) @Max(200) int capacity) {}
    public record ActivityOut(Long id, String title, String description, Instant startsAt, String place, int capacity,
                              int enrolled, List<Map<String, Object>> residents) {}

    private final Appointments appointments;
    private final Activities activities;
    private final Enrollments enrollments;
    private final ResidentRepositories.Residents residents;
    private final ResidentRepositories.Physicians physicians;
    private final ClinicalAccess access;
    private final CurrentUser current;
    private final UserNames names;
    private final AuditService audit;
    private final ZoneId zone;
    private final Clock clock;

    public AgendaController(Appointments appointments, Activities activities, Enrollments enrollments,
                            ResidentRepositories.Residents residents, ResidentRepositories.Physicians physicians,
                            ClinicalAccess access, CurrentUser current, UserNames names, AuditService audit,
                            AppProperties properties, Clock clock) {
        this.appointments = appointments;
        this.activities = activities;
        this.enrollments = enrollments;
        this.residents = residents;
        this.physicians = physicians;
        this.access = access;
        this.current = current;
        this.names = names;
        this.audit = audit;
        this.zone = ZoneId.of(properties.timeZone());
        this.clock = clock;
    }

    private Instant start(LocalDate d) { return d.atStartOfDay(zone).toInstant(); }

    @GetMapping("/appointments")
    @PreAuthorize("hasAuthority('appointments.read')")
    @Transactional(readOnly = true)
    public List<AppointmentOut> appointments(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        AppUser user = current.get();
        LocalDate f = from == null ? LocalDate.now(clock) : from;
        LocalDate t = to == null ? f.plusDays(13) : to;
        var mine = access.restrictedToAssigned(user) ? access.assignedTo(user) : null;
        Map<Long, String> userNames = names.all();
        return appointments.findByStartsAtBetweenOrderByStartsAtAsc(start(f), start(t.plusDays(1))).stream()
                .filter(a -> mine == null || mine.contains(a.getResidentId())).map(a -> out(a, userNames)).toList();
    }

    @GetMapping("/residents/{id}/appointments")
    @PreAuthorize("hasAuthority('appointments.read')")
    @Transactional(readOnly = true)
    public List<AppointmentOut> ofResident(@PathVariable Long id) {
        access.require(current.get(), id);
        Map<Long, String> userNames = names.all();
        return appointments.findByResidentIdOrderByStartsAtDesc(id).stream().map(a -> out(a, userNames)).toList();
    }

    @PostMapping("/appointments")
    @PreAuthorize("hasAuthority('appointments.write')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public AppointmentOut schedule(@Valid @RequestBody AppointmentIn b) {
        AppUser user = current.get();
        Resident r = residents.findById(b.residentId()).orElseThrow(() -> ApiException.notFound("Residente"));
        if (r.getStatus() == Resident.Status.DISCHARGED) {
            throw ApiException.conflict("El residente está dado de baja");
        }
        if (b.physicianId() != null) {
            physicians.findById(b.physicianId()).orElseThrow(() -> ApiException.notFound("Médico"));
        }
        // A resident cannot have two appointments within the same hour.
        if (appointments.residentBusy(r.getId(), b.startsAt().minusSeconds(3599), b.startsAt().plusSeconds(3599))) {
            throw ApiException.conflict(r.fullName() + " ya tiene un turno cerca de ese horario");
        }
        Appointment a = appointments.save(new Appointment(r.getId(), b.physicianId(), b.startsAt(), b.reason(),
                user.getId()));
        audit.record(user.getId(), "create", "appointment", a.getId(), Map.of("resident_id", r.getId(),
                "starts_at", b.startsAt().toString()));
        return out(a, names.all());
    }

    @PostMapping("/appointments/{id}/close")
    @PreAuthorize("hasAuthority('appointments.write')")
    @Transactional
    public AppointmentOut close(@PathVariable Long id, @Valid @RequestBody Close b) {
        Appointment a = appointments.findById(id).orElseThrow(() -> ApiException.notFound("Turno"));
        if (a.getStatus() != Appointment.Status.SCHEDULED) {
            throw ApiException.conflict("El turno ya estaba cerrado");
        }
        a.setStatus(b.status());
        a.setNotes(b.notes());
        audit.record(current.id(), "close", "appointment", id, Map.of("status", b.status()));
        return out(a, names.all());
    }

    private AppointmentOut out(Appointment a, Map<Long, String> userNames) {
        Resident r = residents.findById(a.getResidentId()).orElseThrow();
        String physician = a.getPhysicianId() == null ? "Dr. Luis Anchorena (Vitales)"
                : physicians.findById(a.getPhysicianId()).map(Physician::getFullName).orElse("-");
        return new AppointmentOut(a.getId(), r.getId(), r.fullName(), r.getRoom() == null ? "-" : r.getRoom().getNumber(),
                physician, a.getStartsAt(), a.getReason(), a.getStatus().name(), a.getNotes(),
                userNames.get(a.getCreatedBy()));
    }

    // ---- activities ----------------------------------------------------------------------------

    @GetMapping("/activities")
    @PreAuthorize("hasAuthority('activities.read')")
    @Transactional(readOnly = true)
    public List<ActivityOut> activities(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate f = from == null ? LocalDate.now(clock).minusDays(7) : from;
        LocalDate t = to == null ? LocalDate.now(clock).plusDays(30) : to;
        return activities.findByStartsAtBetweenOrderByStartsAtAsc(start(f), start(t.plusDays(1))).stream()
                .map(this::activityOut).toList();
    }

    @PostMapping("/activities")
    @PreAuthorize("hasAuthority('activities.write')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ActivityOut plan(@Valid @RequestBody ActivityIn b) {
        Activity a = activities.save(new Activity(b.title(), b.description(), b.startsAt(), b.place(), b.capacity(),
                current.id()));
        audit.record(current.id(), "create", "activity", a.getId(), Map.of("title", b.title()));
        return activityOut(a);
    }

    /** The activity row is locked so two enrolments cannot take the last place. */
    @PostMapping("/activities/{id}/residents/{residentId}")
    @PreAuthorize("hasAuthority('activities.enroll')")
    @Transactional
    public ActivityOut enroll(@PathVariable Long id, @PathVariable Long residentId) {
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
        audit.record(current.id(), "enroll", "activity", id, Map.of("resident_id", residentId));
        return activityOut(a);
    }

    @DeleteMapping("/activities/{id}/residents/{residentId}")
    @PreAuthorize("hasAuthority('activities.enroll')")
    @Transactional
    public ActivityOut unenroll(@PathVariable Long id, @PathVariable Long residentId) {
        Activity a = activities.findById(id).orElseThrow(() -> ApiException.notFound("Actividad"));
        enrollments.deleteById(new EnrollmentId(id, residentId));
        audit.record(current.id(), "unenroll", "activity", id, Map.of("resident_id", residentId));
        return activityOut(a);
    }

    private ActivityOut activityOut(Activity a) {
        List<Long> ids = enrollments.findByActivityId(a.getId()).stream().map(Enrollment::getResidentId).toList();
        List<Map<String, Object>> enrolled = residents.findByIdInOrderByLastNameAscFirstNameAsc(ids).stream()
                .map(r -> Map.<String, Object>of("id", r.getId(), "name", r.fullName())).collect(Collectors.toList());
        return new ActivityOut(a.getId(), a.getTitle(), a.getDescription(), a.getStartsAt(), a.getPlace(),
                a.getCapacity(), ids.size(), enrolled);
    }
}
