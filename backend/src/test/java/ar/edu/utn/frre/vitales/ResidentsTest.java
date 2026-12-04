package ar.edu.utn.frre.vitales;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
        assertThat(r.body().toString()).contains("dni");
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
}
