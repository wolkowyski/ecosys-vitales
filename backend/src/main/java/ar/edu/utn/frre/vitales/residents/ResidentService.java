package ar.edu.utn.frre.vitales.residents;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frre.vitales.agenda.AgendaService;
import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.common.Checks;
import ar.edu.utn.frre.vitales.medical.ClinicalData;
import ar.edu.utn.frre.vitales.medical.MedicalRecordService;
import ar.edu.utn.frre.vitales.notifications.NotificationService;
import ar.edu.utn.frre.vitales.nutrition.NutritionService;
import ar.edu.utn.frre.vitales.security.Role;
import ar.edu.utn.frre.vitales.users.AppUser;

/**
 * RU1 and the business use case "Alojar residente" (TPI 2):
 * <ol>
 * <li>Check that the chosen room has a free bed (alternative path 2.1: offer the waiting list).</li>
 * <li>Check that the documentation is complete: DNI, medical history, family doctor, current
 * medication and type of diet (alternative path 5.1: say what is missing).</li>
 * <li>Register the resident, open the medical record and assign the diet.</li>
 * <li>RSW 1.1.3: the manager reviews and confirms the data.</li>
 * </ol>
 */
@Service
public class ResidentService {

    public record Documents(boolean dniCopy, boolean medicalHistory, boolean takesNoMedication) {}

    public record Admission(@NotBlank @Size(max = 60) String firstName, @NotBlank @Size(max = 60) String lastName,
                            @NotBlank @Pattern(regexp = "\\d{7,8}", message = "debe tener 7 u 8 números") String dni,
                            @NotNull @Past LocalDate birthDate, @Size(max = 30) String phone,
                            @Size(max = 160) String address, @NotBlank @Size(max = 120) String emergencyContact,
                            @NotBlank @Size(max = 30) String emergencyPhone, @NotNull Long roomId, Long physicianId,
                            @NotNull @DecimalMin("1") @Digits(integer = 10, fraction = 2) BigDecimal monthlyFee,
                            Long dietId, @Size(max = 200) String dietObjective, @NotNull Documents documents,
                            @Valid ClinicalData clinical) {}

    /** What can change afterwards; the fields that are not sent stay as they are. */
    public record Changes(
            @Size(max = 60) @Pattern(regexp = Checks.HAS_TEXT, message = Checks.HAS_TEXT_MESSAGE) String firstName,
            @Size(max = 60) @Pattern(regexp = Checks.HAS_TEXT, message = Checks.HAS_TEXT_MESSAGE) String lastName,
            @Past LocalDate birthDate, @Size(max = 30) String phone, @Size(max = 160) String address,
            @Size(max = 120) @Pattern(regexp = Checks.HAS_TEXT, message = Checks.HAS_TEXT_MESSAGE) String emergencyContact,
            @Size(max = 30) @Pattern(regexp = Checks.HAS_TEXT, message = Checks.HAS_TEXT_MESSAGE) String emergencyPhone,
            @DecimalMin("1") @Digits(integer = 10, fraction = 2) BigDecimal monthlyFee, Long roomId,
            Long physicianId) {}

    private final ResidentRepositories.Residents residents;
    private final ResidentRepositories.Rooms rooms;
    private final ResidentRepositories.Physicians physicians;
    private final ResidentRepositories.Waitlist waitlist;
    private final ClinicalAccess access;
    private final MedicalRecordService records;
    private final NutritionService nutrition;
    private final AgendaService agenda;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Clock clock;

    public ResidentService(ResidentRepositories.Residents residents, ResidentRepositories.Rooms rooms,
                           ResidentRepositories.Physicians physicians, ResidentRepositories.Waitlist waitlist,
                           ClinicalAccess access, MedicalRecordService records, NutritionService nutrition,
                           AgendaService agenda, NotificationService notifications, AuditService audit, Clock clock) {
        this.residents = residents;
        this.rooms = rooms;
        this.physicians = physicians;
        this.waitlist = waitlist;
        this.access = access;
        this.records = records;
        this.nutrition = nutrition;
        this.agenda = agenda;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public Resident admit(AppUser user, Admission a) {
        if (residents.existsByDni(a.dni())) {
            throw ApiException.conflict("Ya hay un residente registrado con DNI " + a.dni()); // RSW 1.1.6
        }
        Room room = roomWithFreeBed(a.roomId());
        requireDocuments(a);
        Physician physician = physicians.findById(a.physicianId())
                .orElseThrow(() -> ApiException.notFound("Médico de cabecera"));

        Resident resident = residents.save(new Resident(a.firstName().trim(), a.lastName().trim(), a.dni(),
                a.birthDate(), a.emergencyContact(), a.emergencyPhone(), room, physician, LocalDate.now(clock),
                a.monthlyFee()));
        resident.setPhone(a.phone());
        resident.setAddress(a.address());
        records.create(resident, a.clinical() == null ? ClinicalData.EMPTY : a.clinical(), user);
        nutrition.assign(user, resident.getId(), a.dietId(), a.dietObjective());
        audit.record(user.getId(), "admit", "resident", resident.getId(),
                Map.of("dni", resident.getDni(), "room", room.getNumber()));
        notifications.toRoles(List.of(Role.MANAGER), "resident_review", "Nuevo residente para revisar: "
                        + resident.fullName(), "Lo registró " + user.getFullName() + " en la habitación "
                        + room.getNumber() + ". Revisá los datos y confirmá el alta.",
                "/residentes/" + resident.getId());
        return resident;
    }

    private Room roomWithFreeBed(Long roomId) {
        Room room = rooms.lock(roomId).orElseThrow(() -> ApiException.notFound("Habitación"));
        if (residents.occupiedBeds(roomId) >= room.getBeds()) {
            throw ApiException.conflict("La habitación " + room.getNumber()
                    + " no tiene camas libres. Elegí otra o anotalo en la lista de espera.");
        }
        return room;
    }

    private static void requireDocuments(Admission a) {
        List<String> missing = new ArrayList<>();
        if (!a.documents().dniCopy()) missing.add("copia del DNI");
        if (!a.documents().medicalHistory()) missing.add("historial médico");
        if (a.physicianId() == null) missing.add("médico de cabecera");
        if (!a.documents().takesNoMedication() && (a.clinical() == null || a.clinical().medications().isEmpty())) {
            missing.add("medicación que toma (o indicar que no toma)");
        }
        if (a.dietId() == null) missing.add("tipo de alimentación");
        if (!missing.isEmpty()) {
            throw ApiException.invalid("Documentación incompleta: falta " + String.join(", ", missing) + ".");
        }
    }

    @Transactional
    public Resident confirm(AppUser user, Long id) {
        Resident resident = access.lock(user, id);
        if (resident.getStatus() != Resident.Status.PENDING_REVIEW) {
            throw ApiException.conflict("El residente no está pendiente de revisión");
        }
        resident.confirm(user.getId(), clock.instant());
        audit.record(user.getId(), "confirm", "resident", id, null);
        return resident;
    }

    @Transactional
    public Resident update(AppUser user, Long id, Changes c) {
        Resident r = access.lock(user, id);
        Map<String, Object> diff = new LinkedHashMap<>();
        if (c.roomId() != null && (r.getRoom() == null || !c.roomId().equals(r.getRoom().getId()))) {
            Room room = roomWithFreeBed(c.roomId());
            change(diff, "room", r.roomNumber(), room.getNumber(), number -> r.setRoom(room));
        }
        if (c.physicianId() != null && (r.getPhysician() == null || !c.physicianId().equals(r.getPhysician().getId()))) {
            Physician p = physicians.findById(c.physicianId()).orElseThrow(() -> ApiException.notFound("Médico"));
            change(diff, "physician", r.physicianName(), p.getFullName(), name -> r.setPhysician(p));
        }
        change(diff, "firstName", r.getFirstName(), trim(c.firstName()), r::setFirstName);
        change(diff, "lastName", r.getLastName(), trim(c.lastName()), r::setLastName);
        change(diff, "birthDate", r.getBirthDate(), c.birthDate(), r::setBirthDate);
        change(diff, "phone", r.getPhone(), c.phone(), r::setPhone);
        change(diff, "address", r.getAddress(), c.address(), r::setAddress);
        change(diff, "emergencyContact", r.getEmergencyContact(), c.emergencyContact(), r::setEmergencyContact);
        change(diff, "emergencyPhone", r.getEmergencyPhone(), c.emergencyPhone(), r::setEmergencyPhone);
        BigDecimal fee = c.monthlyFee() == null ? null : c.monthlyFee().setScale(2); // as the database keeps it
        change(diff, "monthlyFee", r.getMonthlyFee(), fee, r::setMonthlyFee);
        if (!diff.isEmpty()) {
            audit.record(user.getId(), "update", "resident", id, diff); // RSW 1.1.8 / 1.1.9
        }
        return r;
    }

    private static String trim(String text) {
        return text == null ? null : text.trim();
    }

    /** Sets the new value, if one was sent and it is another, and writes down both for the audit log. */
    private static <T> void change(Map<String, Object> diff, String field, T before, T after, Consumer<T> set) {
        if (after != null && !after.equals(before)) {
            diff.put(field, List.of(String.valueOf(before), String.valueOf(after)));
            set.accept(after);
        }
    }

    /**
     * CUS "Dar de baja un residente": frees the bed, the coming appointments and the places in activities, and tells
     * reception if someone is waiting.
     */
    @Transactional
    public Resident discharge(AppUser user, Long id, String reason) {
        Resident r = access.lock(user, id);
        if (r.getStatus() == Resident.Status.DISCHARGED) {
            throw ApiException.conflict("El residente ya estaba dado de baja");
        }
        r.discharge(LocalDate.now(clock), reason);
        nutrition.end(id);
        int cancelled = agenda.release(id);
        audit.record(user.getId(), "discharge", "resident", id,
                Map.of("reason", reason, "cancelled_appointments", cancelled));
        long waiting = waitlist.countByNotifiedAtIsNull();
        if (waiting > 0) {
            notifications.toRoles(List.of(Role.RECEPTIONIST), "free_bed",
                    "Se liberó una cama en la habitación " + r.roomNumber(),
                    "Hay " + waiting + " persona(s) en la lista de espera para avisar.", "/residentes?tab=waitlist");
        }
        return r;
    }
}
