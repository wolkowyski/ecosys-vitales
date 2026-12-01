package ar.edu.utn.frre.vitales;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import ar.edu.utn.frre.vitales.security.TotpService;
import ar.edu.utn.frre.vitales.users.AppUserRepository;

/** RNF 1.6 / 1.11, RSW 1.2.1, 1.2.2, 1.6.4, 1.6.5, 2.1.1–2.1.3. */
class SecurityTest extends ApiTest {

    @Autowired
    TotpService totp;
    @Autowired
    AppUserRepository users;

    @Test
    void rsw_2_1_1_loginAndCurrentUser() {
        Response me = get("gerente", "/api/auth/me");
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.get("role").asString()).isEqualTo("MANAGER");
        assertThat(me.get("permissions").valueStream().map(n -> n.asString()).toList())
                .contains("records.approve", "users.manage");
    }

    @Test
    void wrongPasswordAndMissingTokenAreRejected() {
        Response bad = send(MockMvcRequestBuilders.post("/api/auth/login"), null,
                Map.of("username", "gerente", "password", "otra"));
        assertThat(bad.status()).isEqualTo(401);
        assertThat(send(MockMvcRequestBuilders.get("/api/residents"), null, null).status()).isEqualTo(401);
    }

    @Test
    void rsw_1_6_5_passwordsAreStoredHashed() {
        assertThat(users.findByUsername("gerente").orElseThrow().getPasswordHash()).startsWith("{bcrypt}");
    }

    @Test
    void rnf_1_6_rolesLimitWhatEachUserCanDo() {
        assertThat(get("cocinero", "/api/residents").status()).isEqualTo(403);          // kitchen sees no residents' files
        assertThat(get("cocinero", "/api/kitchen").status()).isEqualTo(200);            // ...but sees the kitchen list
        assertThat(get("recepcion", "/api/change-requests").status()).isEqualTo(403);
        assertThat(get("enfermero", "/api/finance?from=2026-01-01").status()).isEqualTo(403);
        assertThat(post("administracion", "/api/orders/1/approve", Map.of()).status()).isEqualTo(403);
    }

    @Test
    void rsw_1_2_2_aNurseOnlySeesTheResidentsAssignedToThem() {
        long notMine = -1;
        var mine = texts(get("enfermero", "/api/residents").body(), "lastName");
        for (var r : get("gerente", "/api/residents").body()) {
            if (!mine.contains(r.get("lastName").asString())) {
                notMine = r.get("id").asLong();
                break;
            }
        }
        assertThat(get("enfermero", "/api/residents/" + notMine + "/record").status()).isEqualTo(403);
        assertThat(get("jefa", "/api/residents/" + notMine + "/record").status()).isEqualTo(200);
    }

    @Test
    void rnf_1_11_secondFactorWithAnAuthenticatorApp() {
        Response setup = post("cocina", "/api/auth/2fa/setup", null);
        String secret = setup.get("secret").asString();
        assertThat(setup.get("otpauthUri").asString()).contains("secret=" + secret);
        assertThat(post("cocina", "/api/auth/2fa/enable", Map.of("code", "000000")).status()).isEqualTo(422);
        assertThat(post("cocina", "/api/auth/2fa/enable", Map.of("code", totp.currentCode(secret))).status())
                .isEqualTo(200);

        // From now on the password alone is not enough.
        Response first = send(MockMvcRequestBuilders.post("/api/auth/login"), null,
                Map.of("username", "cocina", "password", "vitales"));
        assertThat(first.get("mfaRequired").asBoolean()).isTrue();
        assertThat(first.body().path("accessToken").isNull() || first.body().path("accessToken").isMissingNode())
                .isTrue();
        String mfaToken = first.get("mfaToken").asString();
        // The intermediate token does not open the API.
        Response withMfaToken = send(MockMvcRequestBuilders.get("/api/auth/me")
                .header("Authorization", "Bearer " + mfaToken), null, null);
        assertThat(withMfaToken.status()).isEqualTo(401);
        assertThat(send(MockMvcRequestBuilders.post("/api/auth/login/2fa"), null,
                Map.of("mfaToken", mfaToken, "code", "111111")).status()).isEqualTo(401);
        Response second = send(MockMvcRequestBuilders.post("/api/auth/login/2fa"), null,
                Map.of("mfaToken", mfaToken, "code", totp.currentCode(secret)));
        assertThat(second.status()).isEqualTo(200);
        assertThat(second.get("accessToken").asString()).isNotBlank();

        // Disable it again so other tests can log in with the password.
        assertThat(post("cocina", "/api/auth/2fa/disable", Map.of("password", "vitales")).status()).isEqualTo(200);
    }

    @Test
    void rsw_2_1_3_temporaryPasswordMustBeChanged() {
        Response created = post("administracion", "/api/users", Map.of("username", "enf.nueva",
                "fullName", "Enfermera Nueva", "role", "NURSE", "password", "temporal123"));
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.get("mustChangePassword").asBoolean()).isTrue();
        long id = created.get("id").asLong();
        Response reset = post("administracion", "/api/users/" + id + "/reset-password", null);
        String temporary = reset.get("temporaryPassword").asString();
        Response login = send(MockMvcRequestBuilders.post("/api/auth/login"), null,
                Map.of("username", "enf.nueva", "password", temporary));
        assertThat(login.status()).isEqualTo(200);
        // Only the manager can create other managers.
        assertThat(post("administracion", "/api/users", Map.of("username", "otro.gerente", "fullName", "X",
                "role", "MANAGER", "password", "temporal123")).status()).isEqualTo(403);
    }
}
