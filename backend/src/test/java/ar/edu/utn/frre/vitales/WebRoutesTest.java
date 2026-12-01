package ar.edu.utn.frre.vitales;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** The React routes are served by index.html, but the built scripts and the API are not. */
class WebRoutesTest extends ApiTest {

    private MvcResult open(String path) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
    }

    @Test
    void reactRoutesGoToTheSinglePageApp() throws Exception {
        assertThat(open("/").getResponse().getForwardedUrl()).isEqualTo("/index.html");
        assertThat(open("/cocina").getResponse().getForwardedUrl()).isEqualTo("/index.html");
        assertThat(open("/residentes/12").getResponse().getForwardedUrl()).isEqualTo("/index.html");
    }

    @Test
    void builtFilesAndTheApiAreNotReplacedByThePage() throws Exception {
        assertThat(open("/assets/index-abc123.js").getResponse().getForwardedUrl()).isNull();
        assertThat(open("/assets/index-abc123.js").getResponse().getStatus()).isEqualTo(404);
        assertThat(open("/favicon.svg").getResponse().getForwardedUrl()).isNull();
        assertThat(open("/api/residents").getResponse().getStatus()).isEqualTo(401);
    }
}
