package ar.edu.utn.frre.vitales.agenda;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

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

    public record AppointmentIn(@NotNull Long residentId, Long physicianId, @NotNull @Future Instant startsAt,
                                @NotBlank @Size(max = 200) String reason) {}
    public record AppointmentOut(Long id, Long residentId, String resident, String room, String physician,
                                 Instant startsAt, String reason, String status, String notes, String createdBy) {}
    public record Close(@NotNull Appointment.Status status, @Size(max = 300) String notes) {}
    public record ActivityIn(@NotBlank @Size(max = 120) String title, @Size(max = 300) String description,
                             @NotNull @Future Instant startsAt, @NotBlank @Size(max = 80) String place,
                             @Min(1) @Max(200) int capacity) {}
    public record Enrolled(Long id, String name) {}
    public record ActivityOut(Long id, String title, String description, Instant startsAt, String place, int capacity,
                              int enrolled, List<Enrolled> residents) {}

    private final AgendaService service;
    private final AgendaRepositories.Appointments appointments;
    private final AgendaRepositories.Activities activities;
    private final AgendaRepositories.Enrollments enrollments;
    private final ResidentRepositories.Residents residents;
    private final ResidentRepositories.Physicians physicians;
    private final ClinicalAccess access;
    private final CurrentUser current;
    private final UserNames names;
    private final Clock clock;

    public AgendaController(AgendaService service, AgendaRepositories.Appointments appointments,
                            AgendaRepositories.Activities activities, AgendaRepositories.Enrollments enrollments,
                            ResidentRepositories.Residents residents, ResidentRepositories.Physicians physicians,
                            ClinicalAccess access, CurrentUser current, UserNames names, Clock clock) {
        this.service = service;
        this.appointments = appointments;
        this.activities = activities;
        this.enrollments = enrollments;
        this.residents = residents;
        this.physicians = physicians;
        this.access = access;
        this.current = current;
        this.names = names;
        this.clock = clock;
    }

    private Instant start(LocalDate day) {
        return day.atStartOfDay(clock.getZone()).toInstant();
    }

    @GetMapping("/appointments")
    @PreAuthorize("hasAuthority('appointments.read')")
    @Transactional(readOnly = true)
    public List<AppointmentOut> appointments(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        AppUser user = current.get();
        LocalDate first = from == null ? LocalDate.now(clock) : from;
        LocalDate last = to == null ? first.plusDays(13) : to;
        Set<Long> mine = access.restrictedToAssigned(user) ? access.assignedTo(user) : null;
        return out(appointments.between(start(first), start(last.plusDays(1))).stream()
                .filter(a -> mine == null || mine.contains(a.getResidentId())).toList());
    }

    @GetMapping("/residents/{id}/appointments")
    @PreAuthorize("hasAuthority('appointments.read')")
    @Transactional(readOnly = true)
    public List<AppointmentOut> ofResident(@PathVariable Long id) {
        access.require(current.get(), id);
        return out(appointments.findByResidentIdOrderByStartsAtDesc(id));
    }

    @PostMapping("/appointments")
    @PreAuthorize("hasAuthority('appointments.write')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public AppointmentOut schedule(@Valid @RequestBody AppointmentIn b) {
        return out(List.of(service.schedule(current.get(), b.residentId(), b.physicianId(), b.startsAt(), b.reason())))
                .getFirst();
    }

    @PostMapping("/appointments/{id}/close")
    @PreAuthorize("hasAuthority('appointments.write')")
    @Transactional
    public AppointmentOut close(@PathVariable Long id, @Valid @RequestBody Close b) {
        return out(List.of(service.close(current.get(), id, b.status(), b.notes()))).getFirst();
    }

    private List<AppointmentOut> out(List<Appointment> list) {
        Map<Long, Resident> residentById = residents.findAllById(list.stream().map(Appointment::getResidentId).toList())
                .stream().collect(Collectors.toMap(Resident::getId, Function.identity()));
        Map<Long, String> physicianNames = physicians.findAll().stream()
                .collect(Collectors.toMap(Physician::getId, Physician::getFullName));
        Map<Long, String> userNames = names.all();
        return list.stream().map(a -> {
            Resident r = residentById.get(a.getResidentId());
            String physician = a.getPhysicianId() == null ? "Dr. Luis Anchorena (Vitales)"
                    : physicianNames.get(a.getPhysicianId());
            return new AppointmentOut(a.getId(), r.getId(), r.fullName(), r.roomNumber(), physician, a.getStartsAt(),
                    a.getReason(), a.getStatus().name(), a.getNotes(), userNames.get(a.getCreatedBy()));
        }).toList();
    }

    // ---- activities ----------------------------------------------------------------------------

    @GetMapping("/activities")
    @PreAuthorize("hasAuthority('activities.read')")
    @Transactional(readOnly = true)
    public List<ActivityOut> activities(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate first = from == null ? LocalDate.now(clock).minusDays(7) : from;
        LocalDate last = to == null ? LocalDate.now(clock).plusDays(30) : to;
        return activitiesOut(activities.between(start(first), start(last.plusDays(1))));
    }

    @PostMapping("/activities")
    @PreAuthorize("hasAuthority('activities.write')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ActivityOut plan(@Valid @RequestBody ActivityIn b) {
        AppUser user = current.get();
        return activitiesOut(List.of(service.plan(user, new Activity(b.title(), b.description(), b.startsAt(),
                b.place(), b.capacity(), user.getId())))).getFirst();
    }

    @PostMapping("/activities/{id}/residents/{residentId}")
    @PreAuthorize("hasAuthority('activities.enroll')")
    @Transactional
    public ActivityOut enroll(@PathVariable Long id, @PathVariable Long residentId) {
        return activitiesOut(List.of(service.enroll(current.get(), id, residentId))).getFirst();
    }

    @DeleteMapping("/activities/{id}/residents/{residentId}")
    @PreAuthorize("hasAuthority('activities.enroll')")
    @Transactional
    public ActivityOut unenroll(@PathVariable Long id, @PathVariable Long residentId) {
        return activitiesOut(List.of(service.unenroll(current.get(), id, residentId))).getFirst();
    }

    private List<ActivityOut> activitiesOut(List<Activity> list) {
        List<Enrollment> places = enrollments.findByActivityIdIn(list.stream().map(Activity::getId).toList());
        Map<Long, Resident> residentById = residents.findAllById(places.stream().map(Enrollment::getResidentId)
                .distinct().toList()).stream().collect(Collectors.toMap(Resident::getId, Function.identity()));
        Map<Long, List<Enrolled>> enrolled = places.stream()
                .sorted(Comparator.comparing(e -> residentById.get(e.getResidentId()).listName()))
                .collect(Collectors.groupingBy(Enrollment::getActivityId, Collectors.mapping(
                        e -> new Enrolled(e.getResidentId(), residentById.get(e.getResidentId()).fullName()),
                        Collectors.toList())));
        return list.stream().map(a -> {
            List<Enrolled> inside = enrolled.getOrDefault(a.getId(), List.of());
            return new ActivityOut(a.getId(), a.getTitle(), a.getDescription(), a.getStartsAt(), a.getPlace(),
                    a.getCapacity(), inside.size(), inside);
        }).toList();
    }
}
