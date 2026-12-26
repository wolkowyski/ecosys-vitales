package ar.edu.utn.frre.vitales.common;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.boot.validation.autoconfigure.ValidationConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** A single clock in the residence's time zone, so tests can replace it. */
@Configuration
public class TimeConfig {

    @Bean
    Clock clock(AppProperties properties) {
        return Clock.system(ZoneId.of(properties.timeZone()));
    }

    /** {@code @Past} and {@code @Future} look at the same clock: at 22:00 in Argentina it is already tomorrow in UTC. */
    @Bean
    ValidationConfigurationCustomizer validationClock(Clock clock) {
        return validation -> validation.clockProvider(() -> clock);
    }
}
