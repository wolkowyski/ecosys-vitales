package ar.edu.utn.frre.vitales;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.convention.TestBean;

import tools.jackson.databind.JsonNode;

import ar.edu.utn.frre.vitales.notifications.AlertService;

/** New Year's Eve at 22:30 in Resistencia, when the server (UTC) is already in January. */
class NearMidnightTest extends ApiTest {

    @TestBean
    Clock clock;
    @Autowired
    AlertService alerts;

    static Clock clock() {
        return Clock.fixed(Instant.parse("2027-01-01T01:30:00Z"), ZoneId.of("America/Argentina/Buenos_Aires"));
    }

    @Test
    void theDayIsTheOneOfTheResidence() {
        assertThat(get("cocina", "/api/kitchen").get("day").asString()).isEqualTo("2026-12-31");
        assertThat(texts(get("recepcion", "/api/fees").body(), "period")).containsOnly("2026-12-01");
        assertThat(get("gerente", "/api/reports/summary").get("to").asString()).isEqualTo("2026-12-31");
    }

    @Test
    void theDemoHasNothingFromTheFuture() {
        List<String> moments = new ArrayList<>(texts(get("jefa", "/api/chat/NURSING").body(), "sentAt"));
        get("recepcion", "/api/fees").body().valueStream().map(f -> f.path("paidAt").asString())
                .filter(at -> !at.isEmpty()).forEach(moments::add);
        assertThat(moments).isNotEmpty().allMatch(at -> !Instant.parse(at).isAfter(clock.instant()));
    }

    @Test
    void tomorrowsReminderCountsOnlyTheAppointmentsThatAreStillOn() {
        // The demo has one for January 1st at 15:00. One more at 00:00 of the 2nd is not for tomorrow.
        long resident = residentId("recepcion", "Medina");
        long cancelled = book(resident, "2027-01-01T12:00:00Z");
        book(resident, "2027-01-02T03:00:00Z");
        post("recepcion", "/api/appointments/" + cancelled + "/close", Map.of("status", "CANCELLED"));
        alerts.run();
        assertThat(texts(get("recepcion", "/api/notifications").body(), "title")).contains("Mañana hay 1 turno(s) médico(s)");
    }

    private long book(long resident, String at) {
        JsonNode booked = post("recepcion", "/api/appointments", Map.of("residentId", resident, "startsAt", at,
                "reason", "Control")).body();
        return booked.get("id").asLong();
    }
}
