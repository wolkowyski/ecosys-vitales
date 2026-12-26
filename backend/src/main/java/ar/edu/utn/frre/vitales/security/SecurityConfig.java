package ar.edu.utn.frre.vitales.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.stream.Stream;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AppProperties;
import ar.edu.utn.frre.vitales.users.AppUser;

/**
 * Stateless security: every API call carries a JWT that says who it is. What that person can do comes from the
 * database on each call ({@link Role}), so a change of role or a disabled account counts at once.
 * The controllers check the permissions with {@code @PreAuthorize}.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /** Held by whoever may use the system: not by an account that still has a temporary password. */
    private static final String READY = "session.ready";

    // The app only loads its own files. Mantine writes styles in the page and the QR of the second factor is a data: image.
    private static final String CONTENT_POLICY = "default-src 'self'; style-src 'self' 'unsafe-inline'; "
            + "img-src 'self' data:; frame-ancestors 'none'; base-uri 'self'; form-action 'self'";

    @Bean
    SecurityFilterChain api(HttpSecurity http, CurrentUser users,
                            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> h.contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_POLICY)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/login/2fa").permitAll()
                        .requestMatchers("/api/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/auth/**").authenticated()
                        .requestMatchers("/api/**").hasAuthority(READY)
                        .anyRequest().permitAll()) // the React app and its assets
                .oauth2ResourceServer(o -> o.jwt(jwt -> jwt.jwtAuthenticationConverter(token -> session(token, users))))
                .exceptionHandling(e -> e.accessDeniedHandler((request, response, denied) -> errors.resolveException(
                        request, response, null, ApiException.forbidden("Cambiá la contraseña temporal antes de seguir"))))
                .addFilterBefore(new ReadableErrors(errors), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    private static JwtAuthenticationToken session(Jwt token, CurrentUser users) {
        AppUser user = users.of(token).orElseThrow(() -> new InvalidBearerTokenException("Session closed"));
        Stream<String> granted = user.isMustChangePassword() ? Stream.empty()
                : Stream.concat(Stream.of(READY), user.getRole().permissions().stream());
        List<GrantedAuthority> authorities = granted.<GrantedAuthority>map(SimpleGrantedAuthority::new).toList();
        return new JwtAuthenticationToken(token, authorities);
    }

    /** Reading the user can fail before any controller runs: the answer is the same readable one (ErrorHandler). */
    private static class ReadableErrors extends OncePerRequestFilter {
        private final HandlerExceptionResolver errors;

        ReadableErrors(HandlerExceptionResolver errors) {
            this.errors = errors;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            try {
                chain.doFilter(request, response);
            } catch (RuntimeException e) {
                if (errors.resolveException(request, response, null, e) == null) {
                    throw e;
                }
            }
        }
    }

    private static SecretKey key(AppProperties properties) {
        return new SecretKeySpec(properties.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(AppProperties properties) {
        return NimbusJwtEncoder.withSecretKey(key(properties)).algorithm(MacAlgorithm.HS256).build();
    }

    /** Decoder for the API: only "access" tokens are accepted. */
    @Bean
    @Primary
    JwtDecoder jwtDecoder(AppProperties properties, Clock clock) {
        OAuth2TokenValidator<Jwt> accessOnly = jwt -> "access".equals(jwt.getClaimAsString(TokenService.TYPE))
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Not an access token", null));
        return decoder(properties, clock, accessOnly);
    }

    /** Decoder for the second step of the login (accepts the short-lived "mfa" tokens). */
    @Bean
    JwtDecoder mfaDecoder(AppProperties properties, Clock clock) {
        return decoder(properties, clock, jwt -> OAuth2TokenValidatorResult.success());
    }

    private static JwtDecoder decoder(AppProperties properties, Clock clock, OAuth2TokenValidator<Jwt> extra) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key(properties)).macAlgorithm(MacAlgorithm.HS256)
                .build();
        JwtTimestampValidator notExpired = new JwtTimestampValidator();
        notExpired.setClock(clock);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(notExpired, extra));
        return decoder;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder(); // bcrypt (RSW 1.6.5)
    }
}
