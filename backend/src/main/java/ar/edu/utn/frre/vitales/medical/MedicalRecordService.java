package ar.edu.utn.frre.vitales.medical;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.ChangeRequest;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.MedicalRecord;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.MedicalRecordVersion;
import ar.edu.utn.frre.vitales.notifications.NotificationService;
import ar.edu.utn.frre.vitales.residents.ClinicalAccess;
import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.security.Role;
import ar.edu.utn.frre.vitales.users.AppUser;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Medical record rules (RU1, RU2, RU5):
 * <ul>
 * <li>Every change creates a new version with a full snapshot, so any earlier state can be seen
 * and restored (RSW 1.1.9, 1.1.10, 1.2.4).</li>
 * <li>A nurse's change to sensitive data (blood type, diagnoses, allergies, medication) does not
 * apply: it becomes a request that the manager or the head nurse approves or rejects (RSW 1.2.7,
 * 1.5.1, 1.5.2). Non-sensitive fields apply at once.</li>
 * <li>Edits carry the version they were based on; if someone else changed the record meanwhile the
 * edit is refused (409) instead of silently overwriting. The record row is locked while editing.</li>
 * </ul>
 */
@Service
public class MedicalRecordService {

    public record Applied(int version, Long pendingRequestId, List<String> appliedFields, List<String> pendingFields) {}

    private static final TypeReference<List<ClinicalData.Medication>> MEDICATIONS = new TypeReference<>() {};
    private static final Map<String, String> LABELS = Map.of("bloodType", "grupo sanguíneo",
            "diagnoses", "diagnósticos", "allergies", "alergias", "medications", "medicación");
    private static final List<Role> APPROVERS = List.of(Role.MANAGER, Role.HEAD_NURSE);

    private final MedicalRepositories.Records records;
    private final MedicalRepositories.Versions versions;
    private final MedicalRepositories.ChangeRequests requests;
    private final ClinicalAccess access;
    private final NotificationService notifications;
    private final AuditService audit;
    private final JsonMapper json;
    private final Clock clock;

    public MedicalRecordService(MedicalRepositories.Records records, MedicalRepositories.Versions versions,
                                MedicalRepositories.ChangeRequests requests, ClinicalAccess access,
                                NotificationService notifications, AuditService audit, JsonMapper json, Clock clock) {
        this.records = records;
        this.versions = versions;
        this.requests = requests;
        this.access = access;
        this.notifications = notifications;
        this.audit = audit;
        this.json = json;
        this.clock = clock;
    }

    // ---- reading ------------------------------------------------------------------------

    public ClinicalData data(MedicalRecord r) {
        return new ClinicalData(r.getBloodType(), r.getDiagnoses(), r.getAllergies(), r.getMobility(),
                r.getClinicalSummary(), r.getObservations(), json.readValue(r.getMedications(), MEDICATIONS));
    }

    public ClinicalData parse(String snapshot) {
        return json.readValue(snapshot, ClinicalData.class);
    }

    public MedicalRecord recordOf(AppUser user, Long residentId) {
        access.require(user, residentId);
        return records.findByResidentId(residentId).orElseThrow(() -> ApiException.notFound("Ficha médica"));
    }

    // ---- creation (admission) --------------------------------------------------------------

    @Transactional
    public MedicalRecord create(Resident resident, ClinicalData initial, AppUser user) {
        Instant now = clock.instant();
        MedicalRecord record = records.save(new MedicalRecord(resident.getId(), now, user.getId()));
        record.apply(initial, json.writeValueAsString(initial.medications()), 1, now, user.getId());
        versions.save(new MedicalRecordVersion(record.getId(), 1, json.writeValueAsString(initial), user.getId(),
                now, "Alta del residente"));
        return record;
    }

    // ---- editing ---------------------------------------------------------------------------

    @Transactional
    public Applied update(AppUser user, Long residentId, ClinicalData proposed, int expectedVersion, String reason) {
        Resident resident = access.require(user, residentId);
        MedicalRecord record = records.lockByResidentId(residentId)
                .orElseThrow(() -> ApiException.notFound("Ficha médica"));
        if (record.getVersion() != expectedVersion) {
            throw ApiException.conflict("La ficha cambió mientras la editabas (ahora está en la versión "
                    + record.getVersion() + "). Recargala para ver los cambios.");
        }
        ClinicalData current = data(record);
        List<String> changed = proposed.changedFields(current);
        if (changed.isEmpty()) {
            return new Applied(record.getVersion(), null, List.of(), List.of());
        }
        List<String> sensitive = changed.stream().filter(ClinicalData.SENSITIVE::contains).toList();
        List<String> direct = changed.stream().filter(f -> !ClinicalData.SENSITIVE.contains(f)).toList();
        String why = blank(reason) ? "Actualización de la ficha" : reason.trim();

        if (user.getRole() == Role.NURSE && !sensitive.isEmpty()) {
            // Apply the harmless part now; the sensitive part waits for approval.
            if (!direct.isEmpty()) {
                saveVersion(record, current.withNonSensitiveFrom(proposed), user, why);
            }
            ClinicalData target = data(record).withSensitiveFrom(proposed);
            ChangeRequest request = requests.save(new ChangeRequest(record.getId(), record.getVersion(),
                    json.writeValueAsString(target), why, user.getId(), clock.instant()));
            notifications.toRoles(APPROVERS, "clinical_approval",
                    "Cambio clínico para aprobar: " + resident.fullName(),
                    user.getFullName() + " propone cambiar " + labels(sensitive) + ". Motivo: " + why,
                    "/aprobaciones");
            audit.record(user.getId(), "change_request", "medical_record", record.getId(),
                    Map.of("request_id", request.getId(), "fields", sensitive));
            return new Applied(record.getVersion(), request.getId(), direct, sensitive);
        }

        saveVersion(record, proposed, user, why);
        reportSensitive(user, resident, sensitive, why);
        return new Applied(record.getVersion(), null, changed, List.of());
    }

    /** RSW 1.2.5: important clinical changes are reported to the manager and the head nurse. */
    private void reportSensitive(AppUser user, Resident resident, List<String> sensitive, String why) {
        if (!sensitive.isEmpty()) {
            notifications.toRoles(APPROVERS.stream().filter(r -> r != user.getRole()).toList(), "clinical_change",
                    "Se modificó la ficha de " + resident.fullName(),
                    user.getFullName() + " cambió " + labels(sensitive) + ". Motivo: " + why,
                    "/residentes/" + resident.getId());
        }
    }

    @Transactional
    public Applied approve(AppUser user, Long requestId, String note) {
        ChangeRequest request = pending(requestId);
        MedicalRecord record = records.lockById(request.getRecordId()).orElseThrow();
        if (record.getVersion() != request.getBaseVersion()) {
            throw ApiException.conflict("La ficha cambió después del pedido (versión " + request.getBaseVersion()
                    + " → " + record.getVersion() + "). Rechazalo y pedí que lo carguen de nuevo.");
        }
        ClinicalData target = parse(request.getProposed());
        List<String> changed = target.changedFields(data(record));
        saveVersion(record, target, user, "Aprobación del pedido #" + request.getId() + ": " + request.getReason());
        request.decide(ChangeRequest.Status.APPROVED, user.getId(), clock.instant(), note);
        notifications.toUser(request.getRequestedBy(), "clinical_decision", "Se aprobó tu cambio en una ficha",
                user.getFullName() + " aprobó el pedido #" + request.getId(), "/residentes/" + record.getResidentId());
        audit.record(user.getId(), "approve", "change_request", request.getId(), Map.of("fields", changed));
        return new Applied(record.getVersion(), null, changed, List.of());
    }

    @Transactional
    public void reject(AppUser user, Long requestId, String note) {
        ChangeRequest request = pending(requestId);
        MedicalRecord record = records.findById(request.getRecordId()).orElseThrow();
        request.decide(ChangeRequest.Status.REJECTED, user.getId(), clock.instant(), note);
        notifications.toUser(request.getRequestedBy(), "clinical_decision", "Se rechazó tu cambio en una ficha",
                user.getFullName() + " rechazó el pedido #" + request.getId()
                        + (blank(note) ? "" : ": " + note), "/residentes/" + record.getResidentId());
        audit.record(user.getId(), "reject", "change_request", request.getId(), Map.of("note", note == null ? "" : note));
    }

    /** RSW 1.1.10: restoring an earlier version creates a new one (history is never rewritten). */
    @Transactional
    public Applied revert(AppUser user, Long residentId, int version, String reason) {
        Resident resident = access.require(user, residentId);
        MedicalRecord record = records.lockByResidentId(residentId).orElseThrow();
        MedicalRecordVersion old = versions.findByRecordIdAndVersion(record.getId(), version)
                .orElseThrow(() -> ApiException.notFound("Versión"));
        ClinicalData target = parse(old.getSnapshot());
        List<String> changed = target.changedFields(data(record));
        String why = "Restauración de la versión " + version + (blank(reason) ? "" : ": " + reason);
        saveVersion(record, target, user, why);
        reportSensitive(user, resident, changed.stream().filter(ClinicalData.SENSITIVE::contains).toList(), why);
        audit.record(user.getId(), "revert", "medical_record", record.getId(), Map.of("to_version", version));
        return new Applied(record.getVersion(), null, changed, List.of());
    }

    private ChangeRequest pending(Long requestId) {
        ChangeRequest request = requests.lock(requestId).orElseThrow(() -> ApiException.notFound("Pedido"));
        if (request.getStatus() != ChangeRequest.Status.PENDING) {
            throw ApiException.conflict("El pedido ya fue resuelto");
        }
        return request;
    }

    private void saveVersion(MedicalRecord record, ClinicalData data, AppUser user, String reason) {
        Instant now = clock.instant();
        int next = record.getVersion() + 1;
        record.apply(data, json.writeValueAsString(data.medications()), next, now, user.getId());
        versions.save(new MedicalRecordVersion(record.getId(), next, json.writeValueAsString(data), user.getId(), now,
                reason));
        audit.record(user.getId(), "update", "medical_record", record.getId(),
                Map.of("version", next, "reason", reason));
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    /** The names of sensitive fields, for the notices. */
    private static String labels(List<String> sensitive) {
        return sensitive.stream().map(LABELS::get).collect(Collectors.joining(", "));
    }
}
