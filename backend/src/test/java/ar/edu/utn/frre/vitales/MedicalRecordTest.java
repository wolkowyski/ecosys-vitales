package ar.edu.utn.frre.vitales;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * RU2 / RU5: the medical record is versioned (RSW 1.1.10), a nurse's sensitive changes wait for
 * the head nurse or the manager (RSW 1.2.4, 1.2.5) and concurrent edits are detected.
 */
class MedicalRecordTest extends ApiTest {

    /** A resident assigned to the nurse "enfermero3", whose records no other test touches. */
    private long myResident() {
        return get("enfermero3", "/api/residents").body().get(0).get("id").asLong();
    }

    private Map<String, Object> edit(JsonNode record, String reason, Map<String, Object> changes) {
        ObjectNode data = ((ObjectNode) record.get("data")).deepCopy();
        changes.forEach((k, v) -> data.set(k, json.valueToTree(v)));
        return Map.of("expectedVersion", record.get("version").asInt(), "reason", reason, "data", data);
    }

    @Test
    void aNurseChangesHarmlessFieldsDirectlyAndSensitiveOnesWithApproval() {
        long id = myResident();
        JsonNode record = get("enfermero3", "/api/residents/" + id + "/record").body();
        int start = record.get("version").asInt();

        Response applied = put("enfermero3", "/api/residents/" + id + "/record", edit(record, "Control semanal",
                Map.of("mobility", "Andador", "allergies", "Penicilina, ibuprofeno")));
        assertThat(applied.status()).isEqualTo(200);
        assertThat(texts2(applied.get("appliedFields"))).containsExactly("mobility");
        assertThat(texts2(applied.get("pendingFields"))).containsExactly("allergies");
        long requestId = applied.get("pendingRequestId").asLong();

        JsonNode now = get("enfermero3", "/api/residents/" + id + "/record").body();
        assertThat(now.get("version").asInt()).isEqualTo(start + 1);
        assertThat(now.get("data").get("mobility").asString()).isEqualTo("Andador");
        assertThat(now.get("data").get("allergies").asString()).isNotEqualTo("Penicilina, ibuprofeno");
        assertThat(now.get("pendingRequests").size()).isEqualTo(1);

        // The nurse cannot approve her own request; the head nurse can.
        assertThat(post("enfermero3", "/api/change-requests/" + requestId + "/approve", Map.of()).status())
                .isEqualTo(403);
        assertThat(texts(get("jefa", "/api/notifications").body(), "title"))
                .anyMatch(t -> t.startsWith("Cambio clínico para aprobar"));
        Response approved = post("jefa", "/api/change-requests/" + requestId + "/approve", Map.of("note", "OK"));
        assertThat(approved.status()).isEqualTo(200);
        JsonNode after = get("jefa", "/api/residents/" + id + "/record").body();
        assertThat(after.get("version").asInt()).isEqualTo(start + 2);
        assertThat(after.get("data").get("allergies").asString()).isEqualTo("Penicilina, ibuprofeno");
        assertThat(post("jefa", "/api/change-requests/" + requestId + "/approve", null).status()).isEqualTo(409);

        // RSW 1.1.10: history shows who changed what, and an old version can be restored.
        JsonNode versions = get("jefa", "/api/residents/" + id + "/record/versions").body();
        assertThat(versions.get(0).get("version").asInt()).isEqualTo(start + 2);
        assertThat(texts2(versions.get(0).get("changedFields"))).containsExactly("allergies");
        Response reverted = post("jefa", "/api/residents/" + id + "/record/revert",
                Map.of("version", start, "reason", "Carga equivocada"));
        assertThat(reverted.status()).isEqualTo(200);
        assertThat(reverted.get("version").asInt()).isEqualTo(start + 3);
        assertThat(texts2(reverted.get("appliedFields"))).contains("mobility", "allergies");
        assertThat(get("enfermero3", "/api/residents/" + id + "/record/versions").body().size())
                .isEqualTo(start + 3);
        assertThat(post("enfermero3", "/api/residents/" + id + "/record/revert", Map.of("version", 1)).status())
                .isEqualTo(403);
    }

    @Test
    void aStaleEditIsRejectedInsteadOfOverwritingSomeoneElsesChange() {
        long id = myResident();
        JsonNode record = get("jefa", "/api/residents/" + id + "/record").body();
        assertThat(put("jefa", "/api/residents/" + id + "/record",
                edit(record, "Primera", Map.of("observations", "Duerme bien"))).status()).isEqualTo(200);
        Response stale = put("enfermero3", "/api/residents/" + id + "/record",
                edit(record, "Segunda", Map.of("observations", "Duerme mal")));
        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.detail()).contains("cambió mientras la editabas");
    }

    @Test
    void anApprovalOverAChangedRecordIsRejected() {
        long id = myResident();
        JsonNode record = get("enfermero3", "/api/residents/" + id + "/record").body();
        long requestId = put("enfermero3", "/api/residents/" + id + "/record",
                edit(record, "Nuevo diagnóstico", Map.of("diagnoses", "Hipertensión arterial")))
                .get("pendingRequestId").asLong();
        // Meanwhile the head nurse edits the record directly.
        JsonNode fresh = get("jefa", "/api/residents/" + id + "/record").body();
        put("jefa", "/api/residents/" + id + "/record", edit(fresh, "Actualización", Map.of("bloodType", "0+")));
        Response approve = post("gerente", "/api/change-requests/" + requestId + "/approve", null);
        assertThat(approve.status()).isEqualTo(409);
        assertThat(post("gerente", "/api/change-requests/" + requestId + "/reject",
                Map.of("note", "Volvé a cargarlo")).status()).isEqualTo(200);
        assertThat(texts(get("enfermero3", "/api/notifications").body(), "title"))
                .contains("Se rechazó tu cambio en una ficha");
    }

    @Test
    void theDemoHasAPendingRequestForTheHeadNurse() {
        JsonNode pending = get("jefa", "/api/change-requests").body();
        assertThat(texts(pending, "residentName")).anyMatch(n -> n.contains("Gauna"));
        JsonNode changes = pending.valueStream().filter(p -> p.get("residentName").asString().contains("Gauna"))
                .findFirst().orElseThrow().get("changes");
        assertThat(texts(changes, "field")).containsExactly("medications");
    }

    @Test
    void careNotesValidateVitalSigns() {
        long id = myResident();
        assertThat(post("enfermero3", "/api/residents/" + id + "/care-notes", Map.of("kind", "CONTROL",
                "description", "Control", "systolic", 400)).status()).isEqualTo(422);
        Response ok = post("enfermero3", "/api/residents/" + id + "/care-notes", Map.of("kind", "CONTROL",
                "description", "Control de la mañana", "systolic", 130, "diastolic", 80, "heartRate", 72));
        assertThat(ok.status()).isEqualTo(201);
        assertThat(ok.get("author").asString()).isEqualTo("Diego Maidana");
    }

    private static List<String> texts2(JsonNode array) {
        return array.valueStream().map(JsonNode::asString).toList();
    }

    /** Asks for a change of allergies as the nurse; returns the id of the request. */
    private long request(long resident, String allergies, String reason) {
        JsonNode record = get("enfermero3", "/api/residents/" + resident + "/record").body();
        return put("enfermero3", "/api/residents/" + resident + "/record",
                edit(record, reason, Map.of("allergies", allergies))).get("pendingRequestId").asLong();
    }

    @Test
    void aRequestIsApprovedOrRejectedButNeverBoth() {
        long id = myResident();
        for (int i = 0; i < 5; i++) {
            long request = request(id, "Alergia " + i, "Prueba");
            List<Integer> statuses = atOnce(List.of(
                    () -> post("jefa", "/api/change-requests/" + request + "/approve", Map.of()).status(),
                    () -> post("gerente", "/api/change-requests/" + request + "/reject", Map.of()).status()));
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        }
    }

    @Test
    void aDecidedRequestStillShowsWhatItChanged() {
        long id = myResident();
        long request = request(id, "Látex", "m".repeat(300)); // the longest reason fits in the history too
        assertThat(post("jefa", "/api/change-requests/" + request + "/approve", Map.of()).status()).isEqualTo(200);
        JsonNode approved = get("jefa", "/api/change-requests?status=APPROVED").body().valueStream()
                .filter(r -> r.get("id").asLong() == request).findFirst().orElseThrow();
        assertThat(texts(approved.get("changes"), "field")).containsExactly("allergies");
        assertThat(texts(approved.get("changes"), "after")).containsExactly("Látex");
        assertThat(texts(approved.get("changes"), "before")).doesNotContain("Látex");
    }
}
