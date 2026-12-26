package ar.edu.utn.frre.vitales;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
@SpringBootTest(properties = "vitales.demo=true")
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

    Response login(String username, String password) {
        return send(MockMvcRequestBuilders.post("/api/auth/login"), null,
                Map.of("username", username, "password", password));
    }

    /** Calls the API with a token that is not the one of a demo user. */
    Response as(String token, MockHttpServletRequestBuilder request, Object body) {
        return send(request.header("Authorization", "Bearer " + token), null, body);
    }

    String token(String username) {
        return tokens.computeIfAbsent(username, u -> {
            Response r = login(u, DemoData.PASSWORD);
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

    /** Runs all the calls at the same time and returns their results in order. */
    static <T> List<T> atOnce(List<Callable<T>> calls) {
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            List<T> results = new ArrayList<>();
            for (Future<T> f : pool.invokeAll(calls)) {
                results.add(f.get());
            }
            return results;
        } catch (InterruptedException | ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Status codes of the same call made {@code times} times at once. */
    static List<Integer> atOnce(int times, Callable<Response> call) {
        return atOnce(Collections.nCopies(times, () -> call.call().status()));
    }

    static List<String> texts(JsonNode array, String field) {
        return array.valueStream().map(n -> n.get(field).asString()).toList();
    }
}
