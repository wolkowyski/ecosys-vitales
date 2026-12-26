package ar.edu.utn.frre.vitales;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import tools.jackson.databind.JsonNode;

/** RU1 / CUN "Alojar residente": RSW 1.1.1–1.1.6 and the manager's review (RSW 1.1.3). */
class ResidentsTest extends ApiTest {

    /** The residence's clock: "tomorrow" is tomorrow in Argentina, wherever the tests run. */
    @Autowired
    Clock clock;

    private long roomWithFreeBeds(boolean free) {
        for (JsonNode room : get("recepcion", "/api/rooms").body()) {
            if ((room.get("free").asLong() > 0) == free) {
                return room.get("id").asLong();
            }
        }
        throw new AssertionError("No room with free=" + free);
    }

    private Map<String, Object> admission(String dni, long roomId) {
        Map<String, Object> body = new HashMap<>();
        body.put("firstName", "Rosa");
        body.put("lastName", "Prueba");
        body.put("dni", dni);
        body.put("birthDate", LocalDate.of(1941, 3, 8).toString());
        body.put("emergencyContact", "Hija: Ana Prueba");
        body.put("emergencyPhone", "3624-555000");
        body.put("roomId", roomId);
        body.put("physicianId", get("recepcion", "/api/physicians").body().get(0).get("id").asLong());
        body.put("monthlyFee", 450000);
        // Reception registers the admission, so it must be able to choose the diet itself.
        body.put("dietId", get("recepcion", "/api/diets").body().get(0).get("id").asLong());
        body.put("documents", Map.of("dniCopy", true, "medicalHistory", true, "takesNoMedication", true));
        return body;
    }

    @Test
    void rsw_1_1_admissionIsReviewedAndConfirmedByTheManager() {
        Response created = post("recepcion", "/api/residents", admission("11222333", roomWithFreeBeds(true)));
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.get("status").asString()).isEqualTo("PENDING_REVIEW");
        long id = created.get("id").asLong();

        // The manager is told there is someone to review.
        assertThat(texts(get("gerente", "/api/notifications").body(), "title"))
                .anyMatch(t -> t.contains("Rosa Prueba") || t.contains("Prueba"));
        assertThat(post("recepcion", "/api/residents/" + id + "/confirm", null).status()).isEqualTo(403);
        Response confirmed = post("gerente", "/api/residents/" + id + "/confirm", null);
        assertThat(confirmed.status()).isEqualTo(200);
        assertThat(confirmed.get("status").asString()).isEqualTo("ACTIVE");
        assertThat(confirmed.get("confirmedBy").asString()).isEqualTo("Dr. Luis Anchorena");
        assertThat(post("gerente", "/api/residents/" + id + "/confirm", null).status()).isEqualTo(409);

        // The new resident gets a medical record and appears in the kitchen list with their diet.
        assertThat(get("jefa", "/api/residents/" + id + "/record").get("version").asInt()).isEqualTo(1);
        assertThat(texts(get("cocinero", "/api/kitchen").get("residents"), "resident"))
                .anyMatch(r -> r.contains("Prueba"));
    }

    @Test
    void rsw_1_1_6_duplicateDniIsRejected() {
        long anyId = get("recepcion", "/api/residents").body().get(0).get("id").asLong();
        String dni = get("recepcion", "/api/residents/" + anyId).get("dni").asString();
        Response r = post("recepcion", "/api/residents", admission(dni, roomWithFreeBeds(true)));
        assertThat(r.status()).isEqualTo(409);
        assertThat(r.detail()).contains(dni);
    }

    @Test
    void aFullRoomSuggestsTheWaitlist() {
        Response r = post("recepcion", "/api/residents", admission("22333444", roomWithFreeBeds(false)));
        assertThat(r.status()).isEqualTo(409);
        assertThat(r.detail()).contains("lista de espera");
    }

    @Test
    void rsw_1_1_2_missingDocumentsAreListed() {
        Map<String, Object> body = admission("33444555", roomWithFreeBeds(true));
        body.put("documents", Map.of("dniCopy", false, "medicalHistory", true, "takesNoMedication", false));
        body.remove("physicianId");
        Response r = post("recepcion", "/api/residents", body);
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.detail()).contains("copia del DNI", "médico de cabecera", "medicación");
    }

    @Test
    void invalidDataIsExplainedField() {
        Map<String, Object> body = admission("12", roomWithFreeBeds(true));
        Response r = post("recepcion", "/api/residents", body);
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.detail()).isEqualTo("Revisá el campo DNI: debe tener 7 u 8 números");
    }

    @Test
    void theKitchenOnlySeesDietsNotClinicalData() {
        Response board = get("cocinero", "/api/kitchen");
        JsonNode first = board.get("residents").get(0);
        assertThat(first.has("diet")).isTrue();
        assertThat(first.has("allergies")).isFalse();
        assertThat(first.has("diagnoses")).isFalse();
        // RSW 1.4.1: filters
        List<String> special = texts(get("cocinero", "/api/kitchen?specialOnly=true").get("residents"), "diet");
        assertThat(special).isNotEmpty();
        assertThat(get("cocinero", "/api/kitchen?specialOnly=true").get("residents").valueStream()
                .allMatch(r -> r.get("special").asBoolean())).isTrue();
        // The demo leaves the soft diet without tomorrow's menu.
        String tomorrow = LocalDate.now(clock).plusDays(1).toString();
        assertThat(get("cocina", "/api/kitchen?day=" + tomorrow).get("dietsWithoutMenu").valueStream()
                .map(JsonNode::asString).toList()).isNotEmpty();
    }

    @Test
    void anErrorNamesTheFieldLikeTheForm() {
        Map<String, Object> body = admission("44555666", roomWithFreeBeds(true));
        body.put("emergencyContact", " ");
        assertThat(post("recepcion", "/api/residents", body).detail())
                .isEqualTo("Revisá el campo contacto de emergencia: falta completarlo");
        body.put("emergencyContact", "x".repeat(121));
        assertThat(post("recepcion", "/api/residents", body).detail()).contains("contacto de emergencia", "120");
    }

    @Test
    void theLastBedIsForOnePersonOnly() {
        JsonNode room = get("recepcion", "/api/rooms").body().valueStream()
                .filter(r -> r.get("free").asLong() > 0).findFirst().orElseThrow();
        long id = room.get("id").asLong();
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Map<String, Object> body = admission("5000000" + i, id);
            calls.add(() -> post("recepcion", "/api/residents", body).status());
        }
        List<Integer> statuses = atOnce(calls);
        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(room.get("free").asLong());
        assertThat(get("recepcion", "/api/rooms").body().valueStream().filter(r -> r.get("id").asLong() == id)
                .findFirst().orElseThrow().get("free").asLong()).isZero();
        for (JsonNode r : get("gerente", "/api/residents?q=500000").body()) { // leave the bed as it was
            post("gerente", "/api/residents/" + r.get("id").asLong() + "/discharge", Map.of("reason", "Prueba"));
        }
    }

    @Test
    void rsw_1_2_2_aNurseCannotDischargeSomeoneElsesResident() {
        List<String> mine = texts(get("enfermero", "/api/residents").body(), "id");
        String other = texts(get("gerente", "/api/residents").body(), "id").stream().filter(id -> !mine.contains(id))
                .findFirst().orElseThrow();
        assertThat(post("enfermero", "/api/residents/" + other + "/discharge", Map.of("reason", "x")).status())
                .isEqualTo(403);
    }

    @Test
    void whoLeavesFreesTheAppointmentsAndActivitiesToCome() {
        long id = post("recepcion", "/api/residents", admission("55666777", roomWithFreeBeds(true))).get("id").asLong();
        post("gerente", "/api/residents/" + id + "/confirm", null);
        Instant soon = clock.instant().plus(6, ChronoUnit.DAYS);
        assertThat(post("recepcion", "/api/appointments", Map.of("residentId", id, "startsAt", soon.toString(),
                "reason", "Control")).status()).isEqualTo(201);
        long activity = post("administracion", "/api/activities", Map.of("title", "Coro", "startsAt", soon.toString(),
                "place", "SUM", "capacity", 1)).get("id").asLong();
        post("recepcion", "/api/activities/" + activity + "/residents/" + id, null);

        assertThat(post("recepcion", "/api/residents/" + id + "/discharge", Map.of("reason", "Se muda con su hija"))
                .status()).isEqualTo(200);
        assertThat(texts(get("recepcion", "/api/residents/" + id + "/appointments").body(), "status"))
                .containsExactly("CANCELLED");
        assertThat(get("recepcion", "/api/activities").body().valueStream()
                .filter(a -> a.get("id").asLong() == activity).findFirst().orElseThrow().get("enrolled").asInt()).isZero();
        assertThat(post("jefa", "/api/residents/" + id + "/diet", Map.of("dietId", 1)).status()).isEqualTo(409);
    }

    @Test
    void thePersonalDataCanBeCorrectedButNotErased() {
        long id = residentId("recepcion", "Ojeda");
        assertThat(patch("recepcion", "/api/residents/" + id, Map.of("firstName", "  ")).status()).isEqualTo(422);
        assertThat(patch("recepcion", "/api/residents/" + id, Map.of("phone", "362 4123456", "monthlyFee", 950000))
                .get("phone").asString()).isEqualTo("362 4123456");
        // Only what really changed is written down.
        String detail = get("gerente", "/api/audit?entity=resident&entityId=" + id).get("items").get(0).get("detail")
                .asString();
        assertThat(detail).contains("phone").doesNotContain("monthlyFee");
    }

    @Test
    void peopleAreFoundWithoutAccentsAndInAnyOrder() {
        for (String q : List.of("fernandez", "FERNÁNDEZ", "fernandez, rosa", "rosa fern", "101")) {
            assertThat(texts(get("recepcion", "/api/residents?q=" + q).body(), "lastName")).as(q).contains("Fernández");
        }
        assertThat(texts(get("cocina", "/api/kitchen?q=101").get("residents"), "resident"))
                .containsExactly("Fernández, Rosa");
    }

    @Test
    void twoChangesOfDietAtOnceLeaveASingleCurrentOne() {
        long id = residentId("jefa", "Cabrera");
        List<Callable<Integer>> calls = new ArrayList<>();
        for (JsonNode diet : get("jefa", "/api/diets").body()) {
            Map<String, Object> body = Map.of("dietId", diet.get("id").asLong());
            calls.add(() -> post("jefa", "/api/residents/" + id + "/diet", body).status());
        }
        assertThat(atOnce(calls)).contains(200).allMatch(status -> status == 200 || status == 409);
        assertThat(get("jefa", "/api/residents/" + id + "/diet-history").body().valueStream()
                .filter(h -> h.get("endDate").isNull()).count()).isEqualTo(1);
        // Reception opens the same tab.
        assertThat(get("recepcion", "/api/residents/" + id + "/diet-history").status()).isEqualTo(200);
    }
}
