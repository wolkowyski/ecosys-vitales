package ar.edu.utn.frre.vitales.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings under the {@code vitales.*} prefix (see application.yml). */
@ConfigurationProperties(prefix = "vitales")
public record AppProperties(String jwtSecret, int jwtHours, String timeZone, boolean demo) {

    /** Default of application.yml: public, because it is in the repository. */
    public static final String DEV_JWT_SECRET = "solo-para-desarrollo-cambiar-en-produccion-0123456789";

    public AppProperties {
        // Without the demo data this is a real deployment: tokens signed with a published key could be forged.
        if (!demo && DEV_JWT_SECRET.equals(jwtSecret)) {
            throw new IllegalStateException("JWT_SECRET must be set when DEMO_DATA is false");
        }
    }
}
