package ar.edu.utn.frre.vitales.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings under the {@code vitales.*} prefix (see application.yml). */
@ConfigurationProperties(prefix = "vitales")
public record AppProperties(String jwtSecret, int jwtHours, String timeZone, boolean demo) {

    /** How every secret written in this public repository starts: anyone could sign a session with them. */
    private static final String PUBLIC_SECRET = "solo-para-desarrollo";

    public AppProperties {
        if (jwtSecret == null || jwtSecret.length() < 32 || (!demo && jwtSecret.startsWith(PUBLIC_SECRET))) {
            throw new IllegalStateException("Set JWT_SECRET to a random text of your own, of 32 characters or more. "
                    + "To try the demo instead, set DEMO_DATA=true.");
        }
    }
}
