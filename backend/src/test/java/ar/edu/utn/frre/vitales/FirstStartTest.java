package ar.edu.utn.frre.vitales;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** A real installation: no demo, an empty database and its own signing key. */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = {"vitales.demo=false", "vitales.jwt-secret=a-random-secret-of-this-installation-0123456789"})
class FirstStartTest extends ApiTest {

    @Test
    void theManagerComesInWithThePasswordOfTheLogAndHasToChangeIt(CapturedOutput output) {
        Matcher line = Pattern.compile("\"gerente\" with the temporary password (\\S+)").matcher(output.getAll());
        assertThat(line.find()).isTrue();
        String token = login("gerente", line.group(1)).get("accessToken").asString();
        assertThat(as(token, MockMvcRequestBuilders.get("/api/users"), null).status()).isEqualTo(403);
        assertThat(as(token, MockMvcRequestBuilders.get("/api/auth/me"), null).get("mustChangePassword").asBoolean()).isTrue();
        assertThat(login("jefa", "vitales").status()).isEqualTo(401); // no demo users
        assertThat(send(MockMvcRequestBuilders.get("/api/health"), null, null).get("demo").asBoolean()).isFalse();
    }
}
