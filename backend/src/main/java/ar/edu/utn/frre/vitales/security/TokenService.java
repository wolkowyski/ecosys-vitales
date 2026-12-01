package ar.edu.utn.frre.vitales.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

import ar.edu.utn.frre.vitales.common.AppProperties;
import ar.edu.utn.frre.vitales.users.AppUser;

/**
 * Session tokens (JWT, HS256). An "access" token opens the API; an "mfa" token only proves
 * that the password was right and must be exchanged, with the one-time code, for an access token.
 */
@Service
public class TokenService {

    public static final String TYPE = "typ";
    private final JwtEncoder encoder;
    private final JwtDecoder mfaDecoder;
    private final AppProperties properties;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, @Qualifier("mfaDecoder") JwtDecoder mfaDecoder, AppProperties properties,
                        Clock clock) {
        this.encoder = encoder;
        this.mfaDecoder = mfaDecoder;
        this.properties = properties;
        this.clock = clock;
    }

    public String accessToken(AppUser user) {
        return issue(user, "access", Duration.ofHours(properties.jwtHours()));
    }

    public String mfaToken(AppUser user) {
        return issue(user, "mfa", Duration.ofMinutes(5));
    }

    /** Returns the user id of a valid MFA token, or null. */
    public Long userFromMfaToken(String token) {
        try {
            Jwt jwt = mfaDecoder.decode(token);
            return "mfa".equals(jwt.getClaimAsString(TYPE)) ? Long.valueOf(jwt.getSubject()) : null;
        } catch (JwtException | NumberFormatException e) {
            return null;
        }
    }

    private String issue(AppUser user, String type, Duration ttl) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("ecosys-vitales").subject(String.valueOf(user.getId()))
                .issuedAt(now).expiresAt(now.plus(ttl)).claim("role", user.getRole().name()).claim(TYPE, type).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
