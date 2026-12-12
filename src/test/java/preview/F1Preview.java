package preview;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.view.RedirectView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.UriComponentsBuilder;
import Internship.Management.System.HomeController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Runs only the F1 presentation layer with sample data on the test classpath. */
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
@Import({F1Preview.Screens.class, HomeController.class})
public class F1Preview {
    public static void main(String[] args) {
        SpringApplication preview = new SpringApplication(F1Preview.class);
        preview.setDefaultProperties(Map.of(
                "spring.config.name", "ims-preview",
                "server.address", "127.0.0.1",
                "server.port", "8080"));
        preview.run(args);
    }

    private record Page(String path, String view) {}

    @RestController
    static class Screens {
        private static final List<Page> PAGES = List.of(
                new Page("/workspace", "frontend/workspace"),
                new Page("/register", "accounts/register"),
                new Page("/verify", "accounts/verification-result"),
                new Page("/login", "accounts/login"),
                new Page("/organizations", "organizations/details"),
                new Page("/organizations/new", "organizations/form"),
                new Page("/organizations/members", "organizations/member-verification"),
                new Page("/offers", "offers/list"),
                new Page("/offers/1", "offers/details"),
                new Page("/offers/new", "offers/form"),
                new Page("/documents", "documents/list"),
                new Page("/applications", "applications/list"),
                new Page("/applications/submit", "applications/submit"),
                new Page("/applications/1", "applications/details"),
                new Page("/applications/1/review", "applications/review"),
                new Page("/internships", "internships/list"),
                new Page("/internships/1", "internships/details"));

        @GetMapping({"/workspace", "/register", "/verify", "/login", "/organizations", "/organizations/new",
                "/organizations/members", "/offers", "/offers/1", "/offers/new", "/documents",
                "/applications", "/applications/submit", "/applications/1", "/applications/1/review",
                "/internships", "/internships/1"})
        RedirectView screen(HttpServletRequest request) {
            String path = (String) request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            Page page = PAGES.stream().filter(p -> p.path().equals(path)).findFirst().orElseThrow();
            UriComponentsBuilder target = UriComponentsBuilder.fromPath("/" + page.view() + ".html");
            for (String name : List.of("state", "stage", "q", "location", "offerId")) {
                if (request.getParameter(name) != null) target.queryParam(name, request.getParameter(name));
            }
            return new RedirectView(target.build().encode().toUriString(), true);
        }

        @GetMapping("/api/preview")
        Map<String, Object> example(@RequestParam String view, @RequestParam(defaultValue = "empty") String state,
                                    @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String location,
                                    @RequestParam(defaultValue = "recruiter") String stage) {
            if (!Set.of("empty", "populated", "error").contains(state)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown preview state");
            }
            if (PAGES.stream().noneMatch(p -> p.view().equals(view))) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
            Map<String, Object> fixture = PreviewModels.forView(view, state);
            switch (view) {
                case "offers/list" -> {
                    fixture.put("formValues", Map.of("q", q, "location", location));
                    if (fixture.get("offers") instanceof List<?> offers) {
                        fixture.put("offers", offers.stream().filter(row -> row instanceof Map<?, ?> offer
                                && (matches(offer.get("title"), q) || matches(offer.get("companyName"), q))
                                && matches(offer.get("location"), location)).toList());
                    }
                }
                case "applications/review" -> {
                    if (stage.equals("university") && fixture.get("application") instanceof Map<?, ?> application) {
                        fixture.put("reviewStage", stage);
                        Map<Object, Object> confirmed = new LinkedHashMap<>(application);
                        confirmed.put("status", "STUDENT_CONFIRMED");
                        fixture.put("application", confirmed);
                    }
                }
            }
            return fixture;
        }

        private static boolean matches(Object field, String query) {
            return field.toString().toLowerCase(Locale.ROOT).contains(query.strip().toLowerCase(Locale.ROOT));
        }

    }
}
