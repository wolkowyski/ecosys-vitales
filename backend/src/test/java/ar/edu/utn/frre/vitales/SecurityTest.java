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
        assertThat(login("gerente", "otra").status()).isEqualTo(401);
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
        Response first = login("cocina", "vitales");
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

    /** A new account that already changed its temporary password; returns its token. */
    private String newAccount(String username, String role) {
        assertThat(post("gerente", "/api/users", Map.of("username", username, "fullName", "Cuenta " + username,
                "role", role, "password", "temporal123")).status()).isEqualTo(201);
        return as(login(username, "temporal123").get("accessToken").asString(),
                MockMvcRequestBuilders.post("/api/auth/password"),
                Map.of("currentPassword", "temporal123", "newPassword", "definitiva123")).get("accessToken").asString();
    }

    private String account(String username) {
        return "/api/users/" + users.findByUsername(username).orElseThrow().getId();
    }

    @Test
    void rsw_2_1_3_temporaryPasswordMustBeChanged() {
        Response created = post("administracion", "/api/users", Map.of("username", "enf.nueva",
                "fullName", "Enfermera Nueva", "role", "NURSE", "password", "temporal123"));
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.get("mustChangePassword").asBoolean()).isTrue();
        String temporary = post("administracion", account("enf.nueva") + "/reset-password", null)
                .get("temporaryPassword").asString();
        String token = login("enf.nueva", temporary).get("accessToken").asString();

        // Until it is changed it only opens the account.
        Response refused = as(token, MockMvcRequestBuilders.get("/api/residents"), null);
        assertThat(refused.status()).isEqualTo(403);
        assertThat(refused.detail()).contains("contraseña temporal");
        assertThat(as(token, MockMvcRequestBuilders.get("/api/auth/me"), null).status()).isEqualTo(200);
        String fresh = as(token, MockMvcRequestBuilders.post("/api/auth/password"),
                Map.of("currentPassword", temporary, "newPassword", "definitiva123")).get("accessToken").asString();
        assertThat(as(fresh, MockMvcRequestBuilders.get("/api/residents"), null).status()).isEqualTo(200);
        assertThat(as(token, MockMvcRequestBuilders.get("/api/auth/me"), null).status()).isEqualTo(401);

        // Only the manager can create other managers.
        assertThat(post("administracion", "/api/users", Map.of("username", "otro.gerente", "fullName", "X",
                "role", "MANAGER", "password", "temporal123")).status()).isEqualTo(403);
    }

    @Test
    void whatHappensToAnAccountCountsForTheSessionsThatAreOpen() {
        String token = newAccount("sesion.abierta", "ADMINISTRATIVE");
        assertThat(as(token, MockMvcRequestBuilders.get("/api/users"), null).status()).isEqualTo(200);

        patch("gerente", account("sesion.abierta"), Map.of("role", "COOK"));
        assertThat(as(token, MockMvcRequestBuilders.get("/api/users"), null).status()).isEqualTo(403);
        assertThat(as(token, MockMvcRequestBuilders.get("/api/kitchen"), null).status()).isEqualTo(200);

        patch("gerente", account("sesion.abierta"), Map.of("active", false));
        assertThat(as(token, MockMvcRequestBuilders.get("/api/diets"), null).status()).isEqualTo(401);

        patch("gerente", account("sesion.abierta"), Map.of("active", true));
        assertThat(as(token, MockMvcRequestBuilders.get("/api/diets"), null).status()).isEqualTo(200);
        post("gerente", account("sesion.abierta") + "/reset-password", null);
        assertThat(as(token, MockMvcRequestBuilders.get("/api/diets"), null).status()).isEqualTo(401);
    }

    @Test
    void nobodyChangesTheirOwnRole() {
        assertThat(patch("gerente", account("gerente"), Map.of("role", "COOK")).status()).isEqualTo(409);
    }

    @Test
    void guessingPasswordsHasToWait() {
        newAccount("adivinada", "COOK");
        for (int i = 0; i < 5; i++) {
            assertThat(login("adivinada", "intento" + i).status()).isEqualTo(401);
        }
        Response sixth = login("adivinada", "definitiva123");
        assertThat(sixth.status()).isEqualTo(429);
        assertThat(sixth.detail()).contains("Demasiados intentos");
        // The person can still come in from another place.
        assertThat(send(MockMvcRequestBuilders.post("/api/auth/login").with(r -> {
            r.setRemoteAddr("10.0.0.7");
            return r;
        }), null, Map.of("username", "adivinada", "password", "definitiva123")).status()).isEqualTo(200);
    }

    @Test
    void guessingTheOneTimeCodeHasToWait() {
        String token = newAccount("con.codigo", "COOK");
        String secret = as(token, MockMvcRequestBuilders.post("/api/auth/2fa/setup"), null).get("secret").asString();
        as(token, MockMvcRequestBuilders.post("/api/auth/2fa/enable"), Map.of("code", totp.currentCode(secret)));
        String wrong = totp.currentCode(secret).equals("123456") ? "654321" : "123456";
        for (int i = 0; i < 5; i++) {
            assertThat(secondStep("con.codigo", wrong).status()).isEqualTo(401);
        }
        // Not even with the right code and a new first step.
        assertThat(secondStep("con.codigo", totp.currentCode(secret)).status()).isEqualTo(429);
    }

    private Response secondStep(String username, String code) {
        String mfaToken = login(username, "definitiva123").get("mfaToken").asString();
        return send(MockMvcRequestBuilders.post("/api/auth/login/2fa"), null, Map.of("mfaToken", mfaToken, "code", code));
    }
}
