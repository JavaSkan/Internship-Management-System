package preview;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.view.RedirectView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Runs the first F1 page against sample offers on the test classpath. */
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
@Import(OfferListPreview.Offers.class)
public class OfferListPreview {
    public static void main(String[] args) {
        SpringApplication preview = new SpringApplication(OfferListPreview.class);
        preview.setDefaultProperties(Map.of(
                "spring.config.name", "ims-offer-preview",
                "server.address", "127.0.0.1",
                "server.port", "8081"));
        preview.run(args);
    }

    public record Offer(String title, String companyName, String location, String workMode) {}

    @RestController
    static class Offers {
        private static final List<String> WORK_MODES = List.of("On-site", "Hybrid", "Remote");
        private static final List<Offer> SAMPLE_OFFERS = List.of(
                new Offer("Software Engineering Intern", "Carthage Labs", "Tunis", "Hybrid"),
                new Offer("Business Analytics Intern", "Medina Analytics", "Sousse", "On-site"),
                new Offer("Product Design Intern", "Studio Atlas", "Tunis", "Remote"));

        @GetMapping({"/", "/offers"})
        RedirectView home() {
            return new RedirectView("/offers/list.html?state=populated", true);
        }

        @GetMapping("/api/preview")
        Map<String, Object> list(@RequestParam(name = "q", defaultValue = "") String q,
                    @RequestParam(name = "location", defaultValue = "") String location,
                    @RequestParam(name = "mode", defaultValue = "") String mode,
                    @RequestParam(name = "role", defaultValue = "STUDENT") String role) {
            String keyword = q.strip();
            String city = location.strip();
            Map<String, String> fieldErrors = new LinkedHashMap<>();

            if (keyword.length() > 80) {
                fieldErrors.put("q", "Enter 80 characters or fewer.");
            }
            if (city.length() > 60) {
                fieldErrors.put("location", "Enter 60 characters or fewer.");
            }
            if (!mode.isEmpty() && !WORK_MODES.contains(mode)) {
                fieldErrors.put("mode", "Choose a work mode from the list.");
            }

            List<Offer> offers = fieldErrors.isEmpty()
                    ? SAMPLE_OFFERS.stream()
                        .filter(offer -> contains(offer.title(), keyword) || contains(offer.companyName(), keyword))
                        .filter(offer -> contains(offer.location(), city))
                        .filter(offer -> mode.isEmpty() || mode.equals(offer.workMode()))
                        .toList()
                    : List.of();
            return Map.of("offers", offers, "formValues", Map.of("q", keyword, "location", city),
                    "workModes", WORK_MODES, "fieldErrors", fieldErrors,
                    "previewView", "offers/list", "previewState", "populated", "previewRole", role);

        }

        private static boolean contains(String value, String query) {
            return value.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
        }
    }
}
