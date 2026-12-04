package ar.edu.utn.frre.vitales.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Outside the demo the app refuses to sign tokens with the development secret. */
class AppPropertiesTest {

    private static final String ZONE = "America/Argentina/Buenos_Aires";

    @Test
    void theDemoAcceptsTheDevelopmentSecret() {
        assertThat(new AppProperties(AppProperties.DEV_JWT_SECRET, 10, ZONE, true).demo()).isTrue();
    }

    @Test
    void aRealDeploymentWithoutItsOwnSecretDoesNotStart() {
        assertThatThrownBy(() -> new AppProperties(AppProperties.DEV_JWT_SECRET, 10, ZONE, false))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("JWT_SECRET");
    }

    @Test
    void aRealDeploymentWithItsOwnSecretStarts() {
        String secret = "a-long-random-secret-from-the-environment-0123456789";
        assertThat(new AppProperties(secret, 10, ZONE, false).jwtSecret()).isEqualTo(secret);
    }
}
