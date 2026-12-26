package ar.edu.utn.frre.vitales;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import tools.jackson.databind.JsonNode;

import ar.edu.utn.frre.vitales.notifications.AlertService;
import ar.edu.utn.frre.vitales.notifications.NotificationRepository;

/** RU6, RU7, RU9, RU10 (fees, agenda, chat, reports) and the daily alerts. */
class AdministrationTest extends ApiTest {

    @Autowired
    Clock clock;
    @Autowired
    AlertService alerts;
    @Autowired
    NotificationRepository notifications;

    @Test
    void aFeeCannotBeChargedTwice() {
        JsonNode unpaid = get("recepcion", "/api/fees").body().valueStream()
                .filter(f -> !f.get("status").asString().equals("PAID")).findFirst().orElseThrow();
        long id = unpaid.get("id").asLong();
        assertThat(post("enfermero", "/api/fees/" + id + "/pay", Map.of("method", "CASH")).status()).isEqualTo(403);
        Response paid = post("recepcion", "/api/fees/" + id + "/pay", Map.of("method", "TRANSFER"));
        assertThat(paid.status()).isEqualTo(200);
        assertThat(paid.get("status").asString()).isEqualTo("PAID");
        assertThat(paid.get("receivedBy").asString()).isEqualTo("Sofía Acosta");
        assertThat(post("administracion", "/api/fees/" + id + "/pay", Map.of("method", "CASH")).status())
                .isEqualTo(409);
        assertThat(get("gerente", "/api/finance?from=2024-01-01").get("income").asDouble()).isPositive();
    }

    @Test
    void appointmentsDoNotOverlapForTheSameResident() {
        long resident = get("recepcion", "/api/residents").body().get(2).get("id").asLong();
        Instant at = Instant.now().plus(9, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
        Map<String, Object> body = Map.of("residentId", resident, "startsAt", at.toString(), "reason", "Cardiología");
        assertThat(post("recepcion", "/api/appointments", body).status()).isEqualTo(201);
        Response overlap = post("recepcion", "/api/appointments", Map.of("residentId", resident,
                "startsAt", at.plus(30, ChronoUnit.MINUTES).toString(), "reason", "Odontología"));
        assertThat(overlap.status()).isEqualTo(409);
        assertThat(post("recepcion", "/api/appointments", Map.of("residentId", resident,
                "startsAt", at.plus(3, ChronoUnit.HOURS).toString(), "reason", "Odontología")).status())
                .isEqualTo(201);
        assertThat(post("recepcion", "/api/appointments", Map.of("residentId", resident,
                "startsAt", "2020-01-01T10:00:00Z", "reason", "Pasado")).status()).isEqualTo(422);
    }

    @Test
    void activitiesRespectTheirCapacity() {
        Response activity = post("administracion", "/api/activities", Map.of("title", "Taller de memoria",
                "startsAt", Instant.now().plus(5, ChronoUnit.DAYS).toString(), "place", "SUM", "capacity", 1));
        assertThat(activity.status()).isEqualTo(201);
        long id = activity.get("id").asLong();
        JsonNode residents = get("recepcion", "/api/residents").body();
        long a = residents.get(0).get("id").asLong();
        long b = residents.get(1).get("id").asLong();
        assertThat(post("recepcion", "/api/activities/" + id + "/residents/" + a, null).status()).isEqualTo(200);
        assertThat(post("recepcion", "/api/activities/" + id + "/residents/" + a, null).status()).isEqualTo(409);
        assertThat(post("recepcion", "/api/activities/" + id + "/residents/" + b, null).status()).isEqualTo(409);
    }

    @Test
    void ru7_chatChannelsFollowTheArea() {
        assertThat(texts(get("cocinero", "/api/chat").body(), "channel")).containsExactly("GENERAL", "KITCHEN");
        assertThat(get("cocinero", "/api/chat/NURSING").status()).isEqualTo(403);
        assertThat(post("jefa", "/api/chat/KITCHEN", Map.of("body", "Hola")).status()).isEqualTo(403);
        assertThat(post("cocinero", "/api/chat/KITCHEN", Map.of("body", "Mañana falta harina")).status())
                .isEqualTo(201);
        long unread = get("cocina", "/api/chat").body().valueStream()
                .filter(c -> c.get("channel").asString().equals("KITCHEN")).findFirst().orElseThrow()
                .get("unread").asLong();
        assertThat(unread).isPositive();
        JsonNode messages = get("cocina", "/api/chat/KITCHEN").body();
        assertThat(messages.get(messages.size() - 1).get("body").asString()).isEqualTo("Mañana falta harina");
        assertThat(get("cocina", "/api/chat").body().valueStream()
                .filter(c -> c.get("channel").asString().equals("KITCHEN")).findFirst().orElseThrow()
                .get("unread").asLong()).isZero();
        assertThat(texts(get("gerente", "/api/chat").body(), "channel"))
                .containsExactly("GENERAL", "NURSING", "KITCHEN", "ADMINISTRATION");
    }

    @Test
    void ru6_reportsAndCsvExport() throws Exception {
        Response summary = get("gerente", "/api/reports/summary");
        assertThat(summary.status()).isEqualTo(200);
        assertThat(summary.get("kpis").get("beds").asInt()).isEqualTo(16);
        assertThat(get("enfermero", "/api/reports/summary").status()).isEqualTo(403);

        MvcResult csv = mvc.perform(MockMvcRequestBuilders.get("/api/reports/residents")
                .header("Authorization", "Bearer " + token("administracion"))).andReturn();
        assertThat(csv.getResponse().getStatus()).isEqualTo(200);
        assertThat(csv.getResponse().getContentType()).startsWith("text/csv");
        String text = csv.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(text).startsWith("﻿");
        assertThat(text.lines().count()).isGreaterThan(10);
        assertThat(get("gerente", "/api/reports/otra-cosa").status()).isEqualTo(404);
        // Every export is audited.
        JsonNode audit = get("gerente", "/api/audit?entity=report").get("items");
        assertThat(texts(audit, "action")).contains("export");
    }

    @Test
    void dailyAlertsAreNotDuplicated() {
        alerts.run();
        long before = notifications.count();
        alerts.run();
        alerts.run();
        assertThat(notifications.count()).isEqualTo(before);
        assertThat(texts(get("gerente", "/api/notifications?limit=200").body(), "kind"))
                .contains("resident_review", "order_approval");
    }

    @Test
    void severalPeopleCanOpenANewMonthAtOnce() {
        String month = YearMonth.now(clock).minusMonths(8).toString();
        assertThat(atOnce(8, () -> get("recepcion", "/api/fees?month=" + month))).containsOnly(200);
        JsonNode fees = get("recepcion", "/api/fees?month=" + month).body();
        assertThat(texts(fees, "residentId")).doesNotHaveDuplicates();
    }

    @Test
    void feesAreIssuedUpToTheNextMonthOnly() {
        YearMonth now = YearMonth.now(clock);
        assertThat(get("recepcion", "/api/fees?month=" + now.plusMonths(1)).body().size()).isPositive();
        assertThat(get("recepcion", "/api/fees?month=" + now.plusMonths(2)).body().size()).isZero();
    }

    @Test
    void anAppointmentIsBookedOnceAndClosedWithAResult() {
        long resident = residentId("recepcion", "Molina");
        String at = clock.instant().plus(12, ChronoUnit.DAYS).toString();
        Map<String, Object> body = Map.of("residentId", resident, "startsAt", at, "reason", "Control");
        assertThat(atOnce(6, () -> post("recepcion", "/api/appointments", body)).stream().filter(s -> s == 201).count())
                .isEqualTo(1);
        long id = get("recepcion", "/api/residents/" + resident + "/appointments").body().get(0).get("id").asLong();
        assertThat(post("recepcion", "/api/appointments/" + id + "/close", Map.of("status", "SCHEDULED")).status())
                .isEqualTo(422);
        assertThat(post("recepcion", "/api/appointments/" + id + "/close", Map.of("status", "CANCELLED")).status())
                .isEqualTo(200);
    }

    @Test
    void theChatOpensInTwoTabsAtOnce() {
        assertThat(atOnce(8, () -> get("administracion", "/api/chat/ADMINISTRATION"))).containsOnly(200);
        post("recepcion", "/api/chat/ADMINISTRATION", Map.of("body", "Llegó la familia de la 105"));
        assertThat(atOnce(8, () -> get("administracion", "/api/chat/ADMINISTRATION"))).containsOnly(200);
    }

    @Test
    void theFileForExcelIsInSpanishAndRunsNothing() throws Exception {
        long id = residentId("recepcion", "Leiva");
        patch("recepcion", "/api/residents/" + id, Map.of("firstName", "=HYPERLINK(\"http://x\";\"y\")"));
        String csv = mvc.perform(MockMvcRequestBuilders.get("/api/reports/residents")
                .header("Authorization", "Bearer " + token("administracion"))).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        patch("recepcion", "/api/residents/" + id, Map.of("firstName", "Osvaldo"));
        assertThat(csv).contains("Leiva;\"'=HYPERLINK(\"\"http://x\"\";\"\"y\"\")\";").contains(";Alojado;;950000,00");
    }

    @Test
    void aRequestThatMakesNoSenseGetsAReadableAnswer() {
        for (String path : List.of("/api/fees?month=hola", "/api/change-requests?status=NADA", "/api/finance")) {
            Response r = get("gerente", path);
            assertThat(r.status()).as(path).isEqualTo(400);
            assertThat(r.detail()).as(path).isNotBlank();
        }
        assertThat(get("gerente", "/api/no-existe").status()).isEqualTo(404);
        assertThat(get("gerente", "/api/audit?page=-1&size=0").status()).isEqualTo(200);
        assertThat(get("gerente", "/api/notifications?limit=0").status()).isEqualTo(200);
    }
}
