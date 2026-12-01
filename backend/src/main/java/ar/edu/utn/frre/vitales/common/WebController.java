package ar.edu.utn.frre.vitales.common;

import java.util.Map;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

/** Health check and the routes of the React app (served from the same jar in production). */
@Controller
public class WebController {

    private final AppProperties properties;

    public WebController(AppProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/api/health")
    @ResponseBody
    public Map<String, Object> health() {
        return Map.of("status", "ok", "demo", properties.demo());
    }

    /**
     * The routes of the single page app (up to two levels, like /residentes/12) go to index.html.
     * The API and the built files under /assets are excluded, and so is anything with a file
     * extension, so a missing script is a 404 instead of the HTML page.
     */
    @GetMapping({"/", "/{page:^(?!api$|assets$)[^\\.]*}", "/{page:^(?!api$|assets$)[^\\.]*}/{detail:[^\\.]*}"})
    public String app() {
        return "forward:/index.html";
    }
}
