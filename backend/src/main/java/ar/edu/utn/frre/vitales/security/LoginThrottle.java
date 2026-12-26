package ar.edu.utn.frre.vitales.security;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import ar.edu.utn.frre.vitales.common.ApiException;

/**
 * Stops whoever tries passwords or one-time codes one after the other: after some failures there is a wait of up to
 * fifteen minutes. It lives in memory because the system runs as a single process.
 */
@Component
public class LoginThrottle {

    private static final Duration WAIT = Duration.ofMinutes(15);
    private static final int CLEAN_UP_FROM = 10_000;

    private record Failures(int count, Instant until) {}

    private final Map<String, Failures> failures = new ConcurrentHashMap<>();
    private final InstantSource clock;

    public LoginThrottle(InstantSource clock) {
        this.clock = clock;
    }

    /** Refuses the attempt if {@code key} already failed {@code limit} times. */
    public void check(String key, int limit) {
        Failures known = failures.get(key);
        Duration left = known == null ? Duration.ZERO : Duration.between(clock.instant(), known.until());
        if (left.isPositive() && known.count() >= limit) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "Demasiados intentos. Esperá " + left.plusSeconds(59).toMinutes() + " min y volvé a probar.");
        }
    }

    public void failed(String key) {
        Instant now = clock.instant();
        if (failures.size() >= CLEAN_UP_FROM) {
            failures.values().removeIf(f -> !f.until().isAfter(now));
        }
        failures.merge(key, new Failures(1, now.plus(WAIT)), (known, first) ->
                known.until().isAfter(now) ? new Failures(known.count() + 1, known.until()) : first);
    }

    public void succeeded(String key) {
        failures.remove(key);
    }
}
