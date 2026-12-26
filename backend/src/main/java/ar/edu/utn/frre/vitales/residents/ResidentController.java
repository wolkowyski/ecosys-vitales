package ar.edu.utn.frre.vitales.residents;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.common.CountById;
import ar.edu.utn.frre.vitales.common.Search;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.DietType;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.ResidentDiet;
import ar.edu.utn.frre.vitales.nutrition.NutritionRepositories;
import ar.edu.utn.frre.vitales.security.CurrentUser;
import ar.edu.utn.frre.vitales.security.Role;
import ar.edu.utn.frre.vitales.users.AppUser;
import ar.edu.utn.frre.vitales.users.AppUserRepository;
import ar.edu.utn.frre.vitales.users.UserNames;

/** RU1: residents, rooms, family doctors, waiting list and nurse assignments. */
@RestController
@RequestMapping("/api")
public class ResidentController {

    public record Discharge(@NotBlank @Size(max = 200) String reason) {}
    public record ResidentRow(Long id, String firstName, String lastName, String dni, int age, String room,
                              String physician, String status, LocalDate admittedOn, String diet, boolean specialDiet,
                              List<String> nurses) {}
    public record ResidentOut(Long id, String firstName, String lastName, String dni, LocalDate birthDate, int age,
                              String phone, String address, String emergencyContact, String emergencyPhone,
                              Long roomId, String room, Long physicianId, String physician, String physicianPhone,
                              LocalDate admittedOn, String status, BigDecimal monthlyFee, String confirmedBy,
                              Instant confirmedAt, LocalDate dischargedOn, String dischargeReason, String diet,
                              String dietObjective, List<NurseOut> nurses) {}
    public record NurseOut(Long id, String name, String role, long residents) {}
    public record RoomOut(Long id, String number, int floor, int beds, long free, List<String> occupants) {}
    public record PhysicianIn(@NotBlank @Size(max = 120) String fullName, @Size(max = 80) String specialty,
                              @Size(max = 30) String phone) {}
    public record WaitIn(@NotBlank @Size(max = 120) String fullName, @Size(max = 120) String contact,
                         @Size(max = 300) String notes) {}

    private final ResidentService service;
    private final ResidentRepositories.Residents residents;
    private final ResidentRepositories.Rooms rooms;
    private final ResidentRepositories.Physicians physicians;
    private final ResidentRepositories.Waitlist waitlist;
    private final ResidentRepositories.Assignments assignments;
    private final NutritionRepositories.ResidentDiets residentDiets;
    private final NutritionRepositories.Diets diets;
    private final AppUserRepository users;
    private final UserNames names;
    private final ClinicalAccess access;
    private final CurrentUser current;
    private final AuditService audit;
    private final Clock clock;

    public ResidentController(ResidentService service, ResidentRepositories.Residents residents,
                              ResidentRepositories.Rooms rooms, ResidentRepositories.Physicians physicians,
                              ResidentRepositories.Waitlist waitlist, ResidentRepositories.Assignments assignments,
                              NutritionRepositories.ResidentDiets residentDiets, NutritionRepositories.Diets diets,
                              AppUserRepository users, UserNames names, ClinicalAccess access, CurrentUser current,
                              AuditService audit, Clock clock) {
        this.service = service;
        this.residents = residents;
        this.rooms = rooms;
        this.physicians = physicians;
        this.waitlist = waitlist;
        this.assignments = assignments;
        this.residentDiets = residentDiets;
        this.diets = diets;
        this.users = users;
        this.names = names;
        this.access = access;
        this.current = current;
        this.audit = audit;
        this.clock = clock;
    }

    /** CUS "Consultar base de datos de residentes"; a nurse sees only the residents assigned to them. */
    @GetMapping("/residents")
    @PreAuthorize("hasAuthority('residents.read')")
    @Transactional(readOnly = true)
    public List<ResidentRow> list(@RequestParam(required = false) String q,
                                  @RequestParam(defaultValue = "current") String status) {
        AppUser user = current.get();
        List<Resident.Status> statuses = switch (status) {
            case "all" -> List.of(Resident.Status.values());
            case "discharged" -> List.of(Resident.Status.DISCHARGED);
            case "pending" -> List.of(Resident.Status.PENDING_REVIEW);
            default -> List.of(Resident.Status.ACTIVE, Resident.Status.PENDING_REVIEW);
        };
        Set<Long> mine = access.restrictedToAssigned(user) ? access.assignedTo(user) : null;
        Predicate<String> matches = Search.words(q);
        String room = q == null ? "" : q.trim();
        List<Resident> found = residents.findByStatusInOrderByLastNameAscFirstNameAsc(statuses).stream()
                .filter(r -> mine == null || mine.contains(r.getId()))
                .filter(r -> matches.test(r.fullName()) || matches.test(r.getDni()) || r.roomNumber().equalsIgnoreCase(room))
                .toList();

        List<Long> ids = found.stream().map(Resident::getId).toList();
        Map<Long, DietType> dietById = diets.findAll().stream().collect(Collectors.toMap(DietType::getId, Function.identity()));
        Map<Long, DietType> dietOf = residentDiets.findByEndDateIsNullAndResidentIdIn(ids).stream()
                .collect(Collectors.toMap(ResidentDiet::getResidentId, d -> dietById.get(d.getDietId()), (a, b) -> a));
        Map<Long, String> userNames = names.all();
        Map<Long, List<String>> nursesOf = assignments.findByResidentIdIn(ids).stream().collect(Collectors.groupingBy(
                NurseAssignment::getResidentId, Collectors.mapping(a -> userNames.get(a.getNurseId()), Collectors.toList())));
        LocalDate today = LocalDate.now(clock);
        return found.stream().map(r -> {
            DietType diet = dietOf.get(r.getId());
            return new ResidentRow(r.getId(), r.getFirstName(), r.getLastName(), r.getDni(), r.ageOn(today),
                    r.roomNumber(), r.physicianName(), r.getStatus().name(), r.getAdmittedOn(),
                    diet == null ? null : diet.getName(), diet != null && diet.isSpecial(),
                    nursesOf.getOrDefault(r.getId(), List.of()));
        }).toList();
    }

    @GetMapping("/residents/{id}")
    @PreAuthorize("hasAuthority('residents.read')")
    @Transactional(readOnly = true)
    public ResidentOut get(@PathVariable Long id) {
        return out(access.require(current.get(), id));
    }

    /** CUS "Registrar nuevo residente" / CUN "Alojar residente". */
    @PostMapping("/residents")
    @PreAuthorize("hasAuthority('residents.write')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ResidentOut admit(@Valid @RequestBody ResidentService.Admission body) {
        return out(service.admit(current.get(), body));
    }

    /** RSW 1.1.3: the manager reviews and confirms a new resident. */
    @PostMapping("/residents/{id}/confirm")
    @PreAuthorize("hasAuthority('residents.confirm')")
    @Transactional
    public ResidentOut confirm(@PathVariable Long id) {
        return out(service.confirm(current.get(), id));
    }

    @PatchMapping("/residents/{id}")
    @PreAuthorize("hasAuthority('residents.write')")
    @Transactional
    public ResidentOut update(@PathVariable Long id, @Valid @RequestBody ResidentService.Changes body) {
        return out(service.update(current.get(), id, body));
    }

    @PostMapping("/residents/{id}/discharge")
    @PreAuthorize("hasAuthority('residents.write')")
    @Transactional
    public ResidentOut discharge(@PathVariable Long id, @Valid @RequestBody Discharge body) {
        return out(service.discharge(current.get(), id, body.reason()));
    }

    // ---- rooms, doctors and waiting list -----------------------------------------------------

    @GetMapping("/rooms")
    @PreAuthorize("hasAuthority('residents.read')")
    @Transactional(readOnly = true)
    public List<RoomOut> rooms() {
        Map<Long, List<String>> occupants = residents.findByStatusInOrderByLastNameAscFirstNameAsc(
                        List.of(Resident.Status.ACTIVE, Resident.Status.PENDING_REVIEW)).stream()
                .filter(r -> r.getRoom() != null)
                .collect(Collectors.groupingBy(r -> r.getRoom().getId(), Collectors.mapping(Resident::fullName,
                        Collectors.toList())));
        return rooms.findAllByOrderByNumberAsc().stream().map(room -> {
            List<String> inside = occupants.getOrDefault(room.getId(), List.of());
            return new RoomOut(room.getId(), room.getNumber(), room.getFloor(), room.getBeds(),
                    room.getBeds() - inside.size(), inside);
        }).toList();
    }

    @GetMapping("/physicians")
    @PreAuthorize("hasAuthority('residents.read') or hasAuthority('appointments.read')")
    public List<Physician> physicians() {
        return physicians.findAllByOrderByFullNameAsc();
    }

    @PostMapping("/physicians")
    @PreAuthorize("hasAuthority('residents.write')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Physician addPhysician(@Valid @RequestBody PhysicianIn body) {
        Physician p = physicians.save(new Physician(body.fullName(), body.specialty(), body.phone()));
        audit.record(current.id(), "create", "physician", p.getId(), Map.of("name", p.getFullName()));
        return p;
    }

    @GetMapping("/waitlist")
    @PreAuthorize("hasAuthority('residents.read')")
    public List<WaitlistEntry> waitlist() {
        return waitlist.findAllByOrderByCreatedAtDesc();
    }

    @PostMapping("/waitlist")
    @PreAuthorize("hasAuthority('residents.write')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public WaitlistEntry addToWaitlist(@Valid @RequestBody WaitIn body) {
        WaitlistEntry entry = waitlist.save(new WaitlistEntry(body.fullName(), body.contact(), body.notes(),
                clock.instant()));
        audit.record(current.id(), "create", "waitlist", entry.getId(), Map.of("name", body.fullName()));
        return entry;
    }

    @PostMapping("/waitlist/{id}/notified")
    @PreAuthorize("hasAuthority('residents.write')")
    @Transactional
    public WaitlistEntry markNotified(@PathVariable Long id) {
        WaitlistEntry entry = waitlist.findById(id).orElseThrow(() -> ApiException.notFound("Registro"));
        entry.setNotifiedAt(clock.instant());
        return entry;
    }

    // ---- nurse assignments (CUS "Asignar enfermero") ---------------------------------------------

    @GetMapping("/nurses")
    @PreAuthorize("hasAuthority('residents.read')")
    @Transactional(readOnly = true)
    public List<NurseOut> nurses() {
        return nurses(users.findByRoleInAndActiveTrue(List.of(Role.NURSE, Role.HEAD_NURSE)));
    }

    private List<NurseOut> nurses(List<AppUser> staff) {
        Map<Long, Long> residentsOf = CountById.toMap(assignments.residentsByNurse());
        return staff.stream().map(u -> new NurseOut(u.getId(), u.getFullName(), u.getRole().label(),
                residentsOf.getOrDefault(u.getId(), 0L))).toList();
    }

    @PostMapping("/residents/{id}/nurses/{nurseId}")
    @PreAuthorize("hasAuthority('nurses.assign')")
    @Transactional
    public ResidentOut assign(@PathVariable Long id, @PathVariable Long nurseId) {
        Resident r = access.lock(current.get(), id);
        AppUser nurse = users.findById(nurseId).orElseThrow(() -> ApiException.notFound("Enfermero"));
        if (nurse.getRole() != Role.NURSE && nurse.getRole() != Role.HEAD_NURSE) {
            throw ApiException.invalid("Solo se pueden asignar enfermeros");
        }
        if (assignments.existsByNurseIdAndResidentId(nurseId, id)) {
            throw ApiException.conflict(nurse.getFullName() + " ya tiene a cargo a este residente");
        }
        assignments.save(new NurseAssignment(nurseId, id, LocalDate.now(clock)));
        audit.record(current.id(), "assign_nurse", "resident", id, Map.of("nurse", nurse.getFullName()));
        return out(r);
    }

    @DeleteMapping("/residents/{id}/nurses/{nurseId}")
    @PreAuthorize("hasAuthority('nurses.assign')")
    @Transactional
    public ResidentOut unassign(@PathVariable Long id, @PathVariable Long nurseId) {
        Resident r = access.require(current.get(), id);
        NurseAssignment a = assignments.findByNurseIdAndResidentId(nurseId, id)
                .orElseThrow(() -> ApiException.notFound("Asignación"));
        assignments.delete(a);
        audit.record(current.id(), "unassign_nurse", "resident", id, Map.of("nurse_id", nurseId));
        return out(r);
    }

    private ResidentOut out(Resident r) {
        ResidentDiet diet = residentDiets.findFirstByResidentIdAndEndDateIsNullOrderByStartDateDesc(r.getId()).orElse(null);
        List<Long> nurseIds = assignments.findByResidentIdIn(List.of(r.getId())).stream()
                .map(NurseAssignment::getNurseId).toList();
        Room room = r.getRoom();
        Physician physician = r.getPhysician();
        return new ResidentOut(r.getId(), r.getFirstName(), r.getLastName(), r.getDni(), r.getBirthDate(),
                r.ageOn(LocalDate.now(clock)), r.getPhone(), r.getAddress(), r.getEmergencyContact(),
                r.getEmergencyPhone(), room == null ? null : room.getId(), room == null ? null : room.getNumber(),
                physician == null ? null : physician.getId(), r.physicianName(),
                physician == null ? null : physician.getPhone(), r.getAdmittedOn(), r.getStatus().name(),
                r.getMonthlyFee(), names.all().get(r.getConfirmedBy()), r.getConfirmedAt(), r.getDischargedOn(),
                r.getDischargeReason(),
                diet == null ? null : diets.findById(diet.getDietId()).map(DietType::getName).orElse(null),
                diet == null ? null : diet.getObjective(), nurses(users.findAllById(nurseIds)));
    }
}
