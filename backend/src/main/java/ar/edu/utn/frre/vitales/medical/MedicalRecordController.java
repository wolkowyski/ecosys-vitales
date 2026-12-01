package ar.edu.utn.frre.vitales.medical;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.CareNote;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.ChangeRequest;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.MedicalRecord;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.MedicalRecordVersion;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.security.CurrentUser;
import ar.edu.utn.frre.vitales.users.AppUser;
import ar.edu.utn.frre.vitales.users.UserNames;

/** Medical record, its versions, the approval of sensitive changes and the care notes. */
@RestController
@RequestMapping("/api")
public class MedicalRecordController {

    public record RecordOut(Long residentId, int version, ClinicalData data, Instant updatedAt, String updatedBy,
                            List<RequestOut> pendingRequests) {}
    public record Edit(@NotNull Integer expectedVersion, String reason, @NotNull @Valid ClinicalData data) {}
    public record VersionOut(int version, Instant changedAt, String changedBy, String reason, List<String> changedFields) {}
    public record Revert(@NotNull Integer version, String reason) {}
    public record Decision(String note) {}
    public record RequestOut(Long id, Long residentId, String residentName, int baseVersion, String reason,
                             String status, String requestedBy, Instant requestedAt, String decidedBy,
                             Instant decidedAt, String decisionNote, List<FieldChange> changes) {}
    public record FieldChange(String field, Object before, Object after) {}
    public record NoteIn(@NotNull CareNote.Kind kind, @NotBlank String description,
                         @Min(50) @Max(260) Integer systolic, @Min(30) @Max(160) Integer diastolic,
                         @Min(20) @Max(220) Integer heartRate,
                         @DecimalMin("33.0") @DecimalMax("43.0") BigDecimal temperature) {}
    public record NoteOut(Long id, Instant at, String kind, String description, Integer systolic, Integer diastolic,
                          Integer heartRate, BigDecimal temperature, String author) {}

    private final MedicalRecordService service;
    private final MedicalRepositories.Records records;
    private final MedicalRepositories.Versions versions;
    private final MedicalRepositories.ChangeRequests requests;
    private final MedicalRepositories.CareNotes notes;
    private final ResidentRepositories.Residents residents;
    private final CurrentUser current;
    private final UserNames names;
    private final AuditService audit;
    private final Clock clock;

    public MedicalRecordController(MedicalRecordService service, MedicalRepositories.Records records,
                                   MedicalRepositories.Versions versions, MedicalRepositories.ChangeRequests requests,
                                   MedicalRepositories.CareNotes notes, ResidentRepositories.Residents residents,
                                   CurrentUser current, UserNames names, AuditService audit, Clock clock) {
        this.service = service;
        this.records = records;
        this.versions = versions;
        this.requests = requests;
        this.notes = notes;
        this.residents = residents;
        this.current = current;
        this.names = names;
        this.audit = audit;
        this.clock = clock;
    }

    @GetMapping("/residents/{id}/record")
    @PreAuthorize("hasAuthority('records.read')")
    @Transactional(readOnly = true)
    public RecordOut record(@PathVariable Long id) {
        AppUser user = current.get();
        MedicalRecord record = service.recordOf(user, id);
        Map<Long, String> userNames = names.all();
        List<RequestOut> pending = requests.findByRecordIdOrderByRequestedAtDesc(record.getId()).stream()
                .filter(r -> r.getStatus() == ChangeRequest.Status.PENDING).map(r -> requestOut(r, record, userNames))
                .toList();
        return new RecordOut(id, record.getVersion(), service.data(record), record.getUpdatedAt(),
                userNames.get(record.getUpdatedBy()), pending);
    }

    @PutMapping("/residents/{id}/record")
    @PreAuthorize("hasAuthority('records.edit')")
    public MedicalRecordService.Applied edit(@PathVariable Long id, @Valid @RequestBody Edit body) {
        return service.update(current.get(), id, body.data(), body.expectedVersion(), body.reason());
    }

    @GetMapping("/residents/{id}/record/versions")
    @PreAuthorize("hasAuthority('records.read')")
    @Transactional(readOnly = true)
    public List<VersionOut> history(@PathVariable Long id) {
        MedicalRecord record = service.recordOf(current.get(), id);
        Map<Long, String> userNames = names.all();
        List<MedicalRecordVersion> all = versions.findByRecordIdOrderByVersionDesc(record.getId());
        List<VersionOut> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            MedicalRecordVersion v = all.get(i);
            List<String> changed = i + 1 < all.size()
                    ? service.parse(v.getSnapshot()).changedFields(service.parse(all.get(i + 1).getSnapshot()))
                    : List.of();
            out.add(new VersionOut(v.getVersion(), v.getChangedAt(), userNames.get(v.getChangedBy()), v.getReason(),
                    changed));
        }
        return out;
    }

    @GetMapping("/residents/{id}/record/versions/{version}")
    @PreAuthorize("hasAuthority('records.read')")
    @Transactional(readOnly = true)
    public ClinicalData version(@PathVariable Long id, @PathVariable int version) {
        MedicalRecord record = service.recordOf(current.get(), id);
        return versions.findByRecordIdAndVersion(record.getId(), version).map(v -> service.parse(v.getSnapshot()))
                .orElseThrow(() -> ApiException.notFound("Versión"));
    }

    @PostMapping("/residents/{id}/record/revert")
    @PreAuthorize("hasAuthority('records.approve')")
    public MedicalRecordService.Applied revert(@PathVariable Long id, @Valid @RequestBody Revert body) {
        return service.revert(current.get(), id, body.version(), body.reason());
    }

    // ---- approvals (RU5) ----------------------------------------------------------------------

    @GetMapping("/change-requests")
    @PreAuthorize("hasAuthority('records.approve')")
    @Transactional(readOnly = true)
    public List<RequestOut> changeRequests(@RequestParam(defaultValue = "PENDING") ChangeRequest.Status status) {
        Map<Long, String> userNames = names.all();
        return requests.findByStatusOrderByRequestedAtAsc(status).stream()
                .map(r -> requestOut(r, records.findById(r.getRecordId()).orElseThrow(), userNames)).toList();
    }

    @PostMapping("/change-requests/{id}/approve")
    @PreAuthorize("hasAuthority('records.approve')")
    public MedicalRecordService.Applied approve(@PathVariable Long id, @RequestBody(required = false) Decision body) {
        return service.approve(current.get(), id, body == null ? null : body.note());
    }

    @PostMapping("/change-requests/{id}/reject")
    @PreAuthorize("hasAuthority('records.approve')")
    public void reject(@PathVariable Long id, @RequestBody(required = false) Decision body) {
        service.reject(current.get(), id, body == null ? null : body.note());
    }

    private RequestOut requestOut(ChangeRequest r, MedicalRecord record, Map<Long, String> userNames) {
        ClinicalData proposed = service.parse(r.getProposed());
        ClinicalData now = service.data(record);
        Map<String, Object> before = now.asMap();
        Map<String, Object> after = proposed.asMap();
        List<FieldChange> changes = proposed.changedFields(now).stream()
                .map(f -> new FieldChange(f, before.get(f), after.get(f))).toList();
        String resident = residents.findById(record.getResidentId()).map(x -> x.fullName()).orElse("");
        return new RequestOut(r.getId(), record.getResidentId(), resident, r.getBaseVersion(), r.getReason(),
                r.getStatus().name(), userNames.get(r.getRequestedBy()), r.getRequestedAt(),
                userNames.get(r.getDecidedBy()), r.getDecidedAt(), r.getDecisionNote(), changes);
    }

    // ---- care notes ("hoja de ficha médica") ---------------------------------------------------

    @GetMapping("/residents/{id}/care-notes")
    @PreAuthorize("hasAuthority('records.read')")
    @Transactional(readOnly = true)
    public List<NoteOut> careNotes(@PathVariable Long id) {
        MedicalRecord record = service.recordOf(current.get(), id);
        Map<Long, String> userNames = names.all();
        return notes.findTop50ByRecordIdOrderByAtDesc(record.getId()).stream()
                .map(n -> new NoteOut(n.getId(), n.getAt(), n.getKind().name(), n.getDescription(), n.getSystolic(),
                        n.getDiastolic(), n.getHeartRate(), n.getTemperature(), userNames.get(n.getAuthorId())))
                .toList();
    }

    @PostMapping("/residents/{id}/care-notes")
    @PreAuthorize("hasAuthority('records.edit')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public NoteOut addCareNote(@PathVariable Long id, @Valid @RequestBody NoteIn body) {
        AppUser user = current.get();
        MedicalRecord record = service.recordOf(user, id);
        CareNote note = notes.save(new CareNote(record.getId(), clock.instant(), body.kind(), body.description(),
                body.systolic(), body.diastolic(), body.heartRate(), body.temperature(), user.getId()));
        audit.record(user.getId(), "create", "care_note", note.getId(), Map.of("resident_id", id, "kind", body.kind()));
        return new NoteOut(note.getId(), note.getAt(), note.getKind().name(), note.getDescription(), note.getSystolic(),
                note.getDiastolic(), note.getHeartRate(), note.getTemperature(), user.getFullName());
    }
}
