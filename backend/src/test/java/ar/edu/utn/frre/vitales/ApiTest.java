package ar.edu.utn.frre.vitales;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import ar.edu.utn.frre.vitales.demo.DemoData;

/**
 * Base for the API tests: the whole application against PostgreSQL (Testcontainers) with the
 * demo data loaded once. Helpers log in as a demo user and call the API as that user.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
abstract class ApiTest {

    public record Response(int status, JsonNode body) {
        JsonNode get(String field) {
            return body.get(field);
        }

        String detail() {
            return body.path("detail").asString();
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;

    private final Map<String, String> tokens = new ConcurrentHashMap<>();

    @BeforeEach
    void clearTokens() {
        tokens.clear();
    }

    String token(String username) {
        return tokens.computeIfAbsent(username, u -> {
            Response r = send(MockMvcRequestBuilders.post("/api/auth/login"), null,
                    Map.of("username", u, "password", DemoData.PASSWORD));
            assertThat(r.status()).as("login " + u).isEqualTo(200);
            return r.get("accessToken").asString();
        });
    }

    Response get(String user, String path) {
        return send(MockMvcRequestBuilders.get(path), user, null);
    }

    Response post(String user, String path, Object body) {
        return send(MockMvcRequestBuilders.post(path), user, body);
    }

    Response put(String user, String path, Object body) {
        return send(MockMvcRequestBuilders.put(path), user, body);
    }

    Response patch(String user, String path, Object body) {
        return send(MockMvcRequestBuilders.patch(path), user, body);
    }

    Response send(MockHttpServletRequestBuilder request, String user, Object body) {
        try {
            if (user != null) {
                request.header("Authorization", "Bearer " + token(user));
            }
            if (body != null) {
                request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
            }
            MvcResult result = mvc.perform(request).andReturn();
            String text = result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            return new Response(result.getResponse().getStatus(), text.isBlank() ? json.createObjectNode() : json.readTree(text));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Id of the first resident in the list visible to {@code user} whose last name matches. */
    long residentId(String user, String lastName) {
        for (JsonNode r : get(user, "/api/residents").body()) {
            if (r.get("lastName").asString().equals(lastName)) {
                return r.get("id").asLong();
            }
        }
        throw new AssertionError("Resident not found: " + lastName);
    }

    static List<String> texts(JsonNode array, String field) {
        return array.valueStream().map(n -> n.get(field).asString()).toList();
    }
}
