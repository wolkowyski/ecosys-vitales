package ar.edu.utn.frre.vitales.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

/** RNF 1.11: the one-time codes follow RFC 6238 (checked with the test vectors of the RFC). */
class TotpServiceTest {

    private static final byte[] RFC_KEY = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Test
    void rfc6238TestVectors() {
        // RFC 6238, appendix B (SHA-1): the last 6 digits of the 8-digit values.
        assertThat(TotpService.codeAt(RFC_KEY, 59 / 30)).isEqualTo("287082");
        assertThat(TotpService.codeAt(RFC_KEY, 1111111109L / 30)).isEqualTo("081804");
        assertThat(TotpService.codeAt(RFC_KEY, 1234567890L / 30)).isEqualTo("005924");
        assertThat(TotpService.codeAt(RFC_KEY, 2000000000L / 30)).isEqualTo("279037");
    }

    @Test
    void base32RoundTrip() {
        String encoded = TotpService.base32(RFC_KEY);
        assertThat(encoded).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        assertThat(TotpService.unbase32(encoded)).isEqualTo(RFC_KEY);
    }

    @Test
    void acceptsTheCurrentAndNeighbourStepsOnly() {
        Instant now = Instant.ofEpochSecond(1_800_000_000L);
        TotpService totp = new TotpService(Clock.fixed(now, ZoneOffset.UTC));
        String secret = totp.newSecret();
        byte[] key = TotpService.unbase32(secret);
        long step = now.getEpochSecond() / 30;
        assertThat(totp.verify(secret, TotpService.codeAt(key, step))).isTrue();
        assertThat(totp.verify(secret, TotpService.codeAt(key, step - 1))).isTrue();
        assertThat(totp.verify(secret, TotpService.codeAt(key, step + 1))).isTrue();
        assertThat(totp.verify(secret, TotpService.codeAt(key, step - 3))).isFalse();
        assertThat(totp.verify(secret, "12345")).isFalse();
        assertThat(totp.otpauthUri(secret, "jefa")).startsWith("otpauth://totp/EcoSys%20Vitales%3Ajefa?secret=");
    }
}
