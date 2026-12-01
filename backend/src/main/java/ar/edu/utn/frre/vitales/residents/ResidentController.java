package ar.edu.utn.frre.vitales.residents;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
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
import ar.edu.utn.frre.vitales.medical.ClinicalData;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.DietType;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.ResidentDiet;
import ar.edu.utn.frre.vitales.nutrition.NutritionRepositories;
import ar.edu.utn.frre.vitales.security.CurrentUser;
import ar.edu.utn.frre.vitales.security.Role;
import ar.edu.utn.frre.vitales.users.AppUser;
import ar.edu.utn.frre.vitales.users.AppUserRepository;

/** RU1: residents, rooms, family doctors, waiting list and nurse assignments. */
@RestController
@RequestMapping("/api")
public class ResidentController {

    public record AdmissionIn(@NotBlank @Size(max = 60) String firstName, @NotBlank @Size(max = 60) String lastName,
                              @NotBlank @Pattern(regexp = "\\d{7,8}", message = "debe tener 7 u 8 números") String dni,
                              @NotNull @Past LocalDate birthDate, String phone, String address,
                              @NotBlank String emergencyContact, @NotBlank String emergencyPhone,
                              @NotNull Long roomId, Long physicianId,
                              @NotNull @DecimalMin("1") BigDecimal monthlyFee, Long dietId, String dietObjective,
                              @NotNull ResidentService.Documents documents, @Valid ClinicalData clinical) {}
    public record ResidentUpdate(String firstName, String lastName, @Past LocalDate birthDate, String phone,
                                 String address, String emergencyContact, String emergencyPhone,
                                 @DecimalMin("1") BigDecimal monthlyFee, Long roomId, Long physicianId) {}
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
    public record PhysicianIn(@NotBlank String fullName, String specialty, String phone) {}
    public record WaitIn(@NotBlank String fullName, String contact, String notes) {}

    private final ResidentService service;
    private final ResidentRepositories.Residents residents;
    private final ResidentRepositories.Rooms rooms;
    private final ResidentRepositories.Physicians physicians;
    private final ResidentRepositories.Waitlist waitlist;
    private final ResidentRepositories.Assignments assignments;
    private final NutritionRepositories.ResidentDiets residentDiets;
    private final NutritionRepositories.Diets diets;
    private final AppUserRepository users;
    private final ClinicalAccess access;
    private final CurrentUser current;
    private final AuditService audit;
    private final Clock clock;

    public ResidentController(ResidentService service, ResidentRepositories.Residents residents,
                              ResidentRepositories.Rooms rooms, ResidentRepositories.Physicians physicians,
                              ResidentRepositories.Waitlist waitlist, ResidentRepositories.Assignments assignments,
                              NutritionRepositories.ResidentDiets residentDiets, NutritionRepositories.Diets diets,
                              AppUserRepository users, ClinicalAccess access, CurrentUser current, AuditService audit,
                              Clock clock) {
        this.service = service;
        this.residents = residents;
        this.rooms = rooms;
        this.physicians = physicians;
        this.waitlist = waitlist;
        this.assignments = assignments;
        this.residentDiets = residentDiets;
        this.diets = diets;
        this.users = users;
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
        List<Resident> found = residents.findByStatusInOrderByLastNameAscFirstNameAsc(statuses);
        if (access.restrictedToAssigned(user)) {
            Set<Long> mine = access.assignedTo(user);
            found = found.stream().filter(r -> mine.contains(r.getId())).toList();
        }
        String term = q == null ? "" : q.trim().toLowerCase();
        if (!term.isEmpty()) {
            found = found.stream().filter(r -> r.getDni().contains(term) || r.fullName().toLowerCase().contains(term)
                    || (r.getRoom() != null && r.getRoom().getNumber().toLowerCase().equals(term))).toList();
        }
        Map<Long, String> dietNames = diets.findAll().stream().collect(Collectors.toMap(DietType::getId, DietType::getName));
        Set<Long> specialDiets = diets.findAll().stream().filter(DietType::isSpecial).map(DietType::getId)
                .collect(Collectors.toSet());
        Map<Long, Long> currentDiet = new HashMap<>();
        residentDiets.findByEndDateIsNullAndResidentIdIn(found.stream().map(Resident::getId).toList())
                .forEach(d -> currentDiet.put(d.getResidentId(), d.getDietId()));
        Map<Long, String> userNames = names();
        Map<Long, List<String>> nursesByResident = assignments.findAll().stream().collect(Collectors.groupingBy(
                NurseAssignment::getResidentId, Collectors.mapping(a -> userNames.get(a.getNurseId()), Collectors.toList())));
        LocalDate today = LocalDate.now(clock);
        return found.stream().map(r -> new ResidentRow(r.getId(), r.getFirstName(), r.getLastName(), r.getDni(),
                Period.between(r.getBirthDate(), today).getYears(), r.getRoom() == null ? "-" : r.getRoom().getNumber(),
                r.getPhysician() == null ? null : r.getPhysician().getFullName(), r.getStatus().name(), r.getAdmittedOn(),
                dietNames.get(currentDiet.get(r.getId())), specialDiets.contains(currentDiet.get(r.getId())),
                nursesByResident.getOrDefault(r.getId(), List.of()))).toList();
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
    public ResidentOut admit(@Valid @RequestBody AdmissionIn b) {
        Resident r = service.admit(current.get(), new ResidentService.Admission(b.firstName(), b.lastName(), b.dni(),
                b.birthDate(), b.phone(), b.address(), b.emergencyContact(), b.emergencyPhone(), b.roomId(),
                b.physicianId(), b.monthlyFee(), b.dietId(), b.dietObjective(), b.documents(), b.clinical()));
        return out(r);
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
    public ResidentOut update(@PathVariable Long id, @Valid @RequestBody ResidentUpdate b) {
        AppUser user = current.get();
        access.require(user, id);
        Map<String, Object> changes = new LinkedHashMap<>();
        if (b.firstName() != null) changes.put("firstName", b.firstName().trim());
        if (b.lastName() != null) changes.put("lastName", b.lastName().trim());
        if (b.birthDate() != null) changes.put("birthDate", b.birthDate());
        if (b.phone() != null) changes.put("phone", b.phone());
        if (b.address() != null) changes.put("address", b.address());
        if (b.emergencyContact() != null) changes.put("emergencyContact", b.emergencyContact());
        if (b.emergencyPhone() != null) changes.put("emergencyPhone", b.emergencyPhone());
        if (b.monthlyFee() != null) changes.put("monthlyFee", b.monthlyFee());
        return out(service.update(user, id, changes, b.roomId(), b.physicianId()));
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
        return rooms.findAllByOrderByNumberAsc().stream().map(room -> new RoomOut(room.getId(), room.getNumber(),
                room.getFloor(), room.getBeds(), service.freeBeds(room), occupants.getOrDefault(room.getId(), List.of())))
                .toList();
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
        Map<Long, Long> counts = assignments.findAll().stream()
                .collect(Collectors.groupingBy(NurseAssignment::getNurseId, Collectors.counting()));
        return users.findByRoleInAndActiveTrue(List.of(Role.NURSE, Role.HEAD_NURSE)).stream()
                .map(u -> new NurseOut(u.getId(), u.getFullName(), u.getRole().label(), counts.getOrDefault(u.getId(), 0L)))
                .toList();
    }

    @PostMapping("/residents/{id}/nurses/{nurseId}")
    @PreAuthorize("hasAuthority('nurses.assign')")
    @Transactional
    public ResidentOut assign(@PathVariable Long id, @PathVariable Long nurseId) {
        Resident r = residents.findById(id).orElseThrow(() -> ApiException.notFound("Residente"));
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
        Resident r = residents.findById(id).orElseThrow(() -> ApiException.notFound("Residente"));
        NurseAssignment a = assignments.findByNurseIdAndResidentId(nurseId, id)
                .orElseThrow(() -> ApiException.notFound("Asignación"));
        assignments.delete(a);
        audit.record(current.id(), "unassign_nurse", "resident", id, Map.of("nurse_id", nurseId));
        return out(r);
    }

    private Map<Long, String> names() {
        Map<Long, String> names = new HashMap<>();
        users.findAll().forEach(u -> names.put(u.getId(), u.getFullName()));
        return names;
    }

    private ResidentOut out(Resident r) {
        Map<Long, String> userNames = names();
        ResidentDiet diet = residentDiets.findFirstByResidentIdAndEndDateIsNullOrderByStartDateDesc(r.getId()).orElse(null);
        Map<Long, Long> counts = assignments.findAll().stream()
                .collect(Collectors.groupingBy(NurseAssignment::getNurseId, Collectors.counting()));
        List<NurseOut> nurses = assignments.findByResidentId(r.getId()).stream()
                .map(a -> users.findById(a.getNurseId()).orElseThrow())
                .map(u -> new NurseOut(u.getId(), u.getFullName(), u.getRole().label(), counts.getOrDefault(u.getId(), 0L)))
                .toList();
        return new ResidentOut(r.getId(), r.getFirstName(), r.getLastName(), r.getDni(), r.getBirthDate(),
                Period.between(r.getBirthDate(), LocalDate.now(clock)).getYears(), r.getPhone(), r.getAddress(),
                r.getEmergencyContact(), r.getEmergencyPhone(), r.getRoom() == null ? null : r.getRoom().getId(),
                r.getRoom() == null ? null : r.getRoom().getNumber(),
                r.getPhysician() == null ? null : r.getPhysician().getId(),
                r.getPhysician() == null ? null : r.getPhysician().getFullName(),
                r.getPhysician() == null ? null : r.getPhysician().getPhone(), r.getAdmittedOn(), r.getStatus().name(),
                r.getMonthlyFee(), userNames.get(r.getConfirmedBy()), r.getConfirmedAt(), r.getDischargedOn(),
                r.getDischargeReason(), diet == null ? null : diets.findById(diet.getDietId()).map(DietType::getName).orElse(null),
                diet == null ? null : diet.getObjective(), nurses);
    }
}
