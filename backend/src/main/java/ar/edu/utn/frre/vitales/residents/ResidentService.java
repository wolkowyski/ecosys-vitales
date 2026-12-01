package ar.edu.utn.frre.vitales.residents;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.medical.ClinicalData;
import ar.edu.utn.frre.vitales.medical.MedicalRecordService;
import ar.edu.utn.frre.vitales.notifications.NotificationService;
import ar.edu.utn.frre.vitales.nutrition.NutritionRepositories;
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

    public record Admission(String firstName, String lastName, String dni, LocalDate birthDate, String phone,
                            String address, String emergencyContact, String emergencyPhone, Long roomId,
                            Long physicianId, BigDecimal monthlyFee, Long dietId, String dietObjective,
                            Documents documents, ClinicalData clinical) {}

    private final ResidentRepositories.Residents residents;
    private final ResidentRepositories.Rooms rooms;
    private final ResidentRepositories.Physicians physicians;
    private final ResidentRepositories.Waitlist waitlist;
    private final NutritionRepositories.Diets diets;
    private final NutritionRepositories.ResidentDiets residentDiets;
    private final MedicalRecordService records;
    private final NutritionService nutrition;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Clock clock;

    public ResidentService(ResidentRepositories.Residents residents, ResidentRepositories.Rooms rooms,
                           ResidentRepositories.Physicians physicians, ResidentRepositories.Waitlist waitlist,
                           NutritionRepositories.Diets diets, NutritionRepositories.ResidentDiets residentDiets,
                           MedicalRecordService records, NutritionService nutrition,
                           NotificationService notifications, AuditService audit, Clock clock) {
        this.residents = residents;
        this.rooms = rooms;
        this.physicians = physicians;
        this.waitlist = waitlist;
        this.diets = diets;
        this.residentDiets = residentDiets;
        this.records = records;
        this.nutrition = nutrition;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    public long freeBeds(Room room) {
        return room.getBeds() - residents.occupiedBeds(room.getId());
    }

    @Transactional
    public Resident admit(AppUser user, Admission a) {
        if (residents.existsByDni(a.dni())) {
            throw ApiException.conflict("Ya hay un residente registrado con DNI " + a.dni()); // RSW 1.1.6
        }
        Room room = rooms.findById(a.roomId()).orElseThrow(() -> ApiException.notFound("Habitación"));
        if (freeBeds(room) <= 0) {
            throw ApiException.conflict("La habitación " + room.getNumber()
                    + " no tiene camas libres. Elegí otra o anotalo en la lista de espera.");
        }
        List<String> missing = new ArrayList<>();
        if (a.documents() == null || !a.documents().dniCopy()) missing.add("copia del DNI");
        if (a.documents() == null || !a.documents().medicalHistory()) missing.add("historial médico");
        if (a.physicianId() == null) missing.add("médico de cabecera");
        boolean noMeds = a.documents() != null && a.documents().takesNoMedication();
        if (!noMeds && (a.clinical() == null || a.clinical().medications().isEmpty())) {
            missing.add("medicación que toma (o indicar que no toma)");
        }
        if (a.dietId() == null) missing.add("tipo de alimentación");
        if (!missing.isEmpty()) {
            throw ApiException.invalid("Documentación incompleta: falta " + String.join(", ", missing) + ".");
        }
        Physician physician = physicians.findById(a.physicianId())
                .orElseThrow(() -> ApiException.notFound("Médico de cabecera"));
        diets.findById(a.dietId()).orElseThrow(() -> ApiException.notFound("Tipo de alimentación"));

        Resident resident = residents.save(new Resident(a.firstName().trim(), a.lastName().trim(), a.dni(),
                a.birthDate(), a.emergencyContact(), a.emergencyPhone(), room, physician, LocalDate.now(clock),
                a.monthlyFee()));
        resident.setPhone(a.phone());
        resident.setAddress(a.address());
        records.create(resident, a.clinical() == null ? new ClinicalData(null, null, null, null, null, null, List.of())
                : a.clinical(), user);
        nutrition.assign(user, resident.getId(), a.dietId(), a.dietObjective());
        audit.record(user.getId(), "admit", "resident", resident.getId(),
                Map.of("dni", resident.getDni(), "room", room.getNumber()));
        notifications.toRoles(List.of(Role.MANAGER), "resident_review", "Nuevo residente para revisar: "
                        + resident.fullName(), "Lo registró " + user.getFullName() + " en la habitación "
                        + room.getNumber() + ". Revisá los datos y confirmá el alta.",
                "/residentes/" + resident.getId(), null);
        return resident;
    }

    @Transactional
    public Resident confirm(AppUser user, Long id) {
        Resident resident = residents.findById(id).orElseThrow(() -> ApiException.notFound("Residente"));
        if (resident.getStatus() != Resident.Status.PENDING_REVIEW) {
            throw ApiException.conflict("El residente no está pendiente de revisión");
        }
        resident.confirm(user.getId(), clock.instant());
        audit.record(user.getId(), "confirm", "resident", id, null);
        return resident;
    }

    @Transactional
    public Resident update(AppUser user, Long id, Map<String, Object> changes, Long roomId, Long physicianId) {
        Resident r = residents.findById(id).orElseThrow(() -> ApiException.notFound("Residente"));
        Map<String, Object> diff = new LinkedHashMap<>();
        if (roomId != null && (r.getRoom() == null || !roomId.equals(r.getRoom().getId()))) {
            Room room = rooms.findById(roomId).orElseThrow(() -> ApiException.notFound("Habitación"));
            if (freeBeds(room) <= 0) {
                throw ApiException.conflict("La habitación " + room.getNumber() + " no tiene camas libres");
            }
            diff.put("room", List.of(r.getRoom() == null ? "-" : r.getRoom().getNumber(), room.getNumber()));
            r.setRoom(room);
        }
        if (physicianId != null && (r.getPhysician() == null || !physicianId.equals(r.getPhysician().getId()))) {
            Physician p = physicians.findById(physicianId).orElseThrow(() -> ApiException.notFound("Médico"));
            diff.put("physician", List.of(r.getPhysician() == null ? "-" : r.getPhysician().getFullName(),
                    p.getFullName()));
            r.setPhysician(p);
        }
        changes.forEach((field, value) -> {
            Object before = switch (field) {
                case "firstName" -> r.getFirstName();
                case "lastName" -> r.getLastName();
                case "phone" -> r.getPhone();
                case "address" -> r.getAddress();
                case "emergencyContact" -> r.getEmergencyContact();
                case "emergencyPhone" -> r.getEmergencyPhone();
                case "monthlyFee" -> r.getMonthlyFee();
                case "birthDate" -> r.getBirthDate();
                default -> throw new IllegalArgumentException(field);
            };
            if (!Objects.equals(before, value)) {
                diff.put(field, java.util.Arrays.asList(String.valueOf(before), String.valueOf(value)));
                switch (field) {
                    case "firstName" -> r.setFirstName((String) value);
                    case "lastName" -> r.setLastName((String) value);
                    case "phone" -> r.setPhone((String) value);
                    case "address" -> r.setAddress((String) value);
                    case "emergencyContact" -> r.setEmergencyContact((String) value);
                    case "emergencyPhone" -> r.setEmergencyPhone((String) value);
                    case "monthlyFee" -> r.setMonthlyFee((BigDecimal) value);
                    case "birthDate" -> r.setBirthDate((LocalDate) value);
                    default -> { }
                }
            }
        });
        if (!diff.isEmpty()) {
            audit.record(user.getId(), "update", "resident", id, diff); // RSW 1.1.8 / 1.1.9
        }
        return r;
    }

    /** CUS "Dar de baja un residente": frees the bed and tells reception if someone is waiting. */
    @Transactional
    public Resident discharge(AppUser user, Long id, String reason) {
        Resident r = residents.findById(id).orElseThrow(() -> ApiException.notFound("Residente"));
        if (r.getStatus() == Resident.Status.DISCHARGED) {
            throw ApiException.conflict("El residente ya estaba dado de baja");
        }
        String room = r.getRoom() == null ? "-" : r.getRoom().getNumber();
        r.discharge(LocalDate.now(clock), reason);
        residentDiets.findFirstByResidentIdAndEndDateIsNullOrderByStartDateDesc(id)
                .ifPresent(d -> d.close(LocalDate.now(clock)));
        audit.record(user.getId(), "discharge", "resident", id, Map.of("reason", reason == null ? "" : reason));
        int waiting = waitlist.findByNotifiedAtIsNullOrderByCreatedAtAsc().size();
        if (waiting > 0) {
            notifications.toRoles(List.of(Role.RECEPTIONIST), "free_bed", "Se liberó una cama en la habitación " + room,
                    "Hay " + waiting + " persona(s) en la lista de espera para avisar.", "/residentes?tab=espera", null);
        }
        return r;
    }
}
