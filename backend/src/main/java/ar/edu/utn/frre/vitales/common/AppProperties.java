package ar.edu.utn.frre.vitales.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings under the {@code vitales.*} prefix (see application.yml). */
@ConfigurationProperties(prefix = "vitales")
public record AppProperties(String jwtSecret, int jwtHours, String timeZone, boolean demo) {
}
