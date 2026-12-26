package ar.edu.utn.frre.vitales.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class LoginThrottleTest {

    private Instant now = Instant.parse("2026-12-26T12:00:00Z");
    private final LoginThrottle throttle = new LoginThrottle(() -> now);

    @Test
    void theWaitEndsAfterFifteenMinutesFromTheFirstFailure() {
        for (int i = 0; i < 3; i++) {
            throttle.failed("ana");
        }
        assertThatThrownBy(() -> throttle.check("ana", 3)).hasMessageContaining("Esperá 15 min");
        assertThatCode(() -> throttle.check("luis", 3)).doesNotThrowAnyException();
        now = now.plus(Duration.ofMinutes(15));
        assertThatCode(() -> throttle.check("ana", 3)).doesNotThrowAnyException();
        throttle.failed("ana"); // starts counting again
        assertThatCode(() -> throttle.check("ana", 2)).doesNotThrowAnyException();
    }

    @Test
    void comingInForgetsTheFailures() {
        throttle.failed("ana");
        throttle.succeeded("ana");
        assertThatCode(() -> throttle.check("ana", 1)).doesNotThrowAnyException();
    }
}
