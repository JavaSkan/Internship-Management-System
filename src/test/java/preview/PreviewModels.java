package preview;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** The F1 launcher and browser-only preview use the same fictional records. */
public final class PreviewModels {
    private record Model(Map<String, Object> always, Map<String, Object> populated,
                         Map<String, Map<String, Object>> roles, Map<String, Map<String, Object>> stages,
                         Map<String, Object> error, Map<String, Object> mailFailed) { }

    private static final Map<String, Model> MODELS = loadModels();

    private PreviewModels() { }

    private static Map<String, Model> loadModels() {
        try (var input = PreviewModels.class.getResourceAsStream("/static/mock/preview-fixtures.json")) {
            return JsonMapper.shared().readValue(Objects.requireNonNull(input), new TypeReference<>() {});
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read the preview fixtures.", exception);
        }
    }

    public static Map<String, Object> forView(String view, String state, String role, String stage, Long id) {
        Map<String, Object> data = new HashMap<>();
        data.put("previewView", view);
        data.put("previewState", state);
        data.put("previewRole", role);
        data.put("canCreateOrganization", true);
        data.put("canPublish", role.equals("COMPANY_RECRUITER"));
        Model model = MODELS.get(view);
        if (model == null) return data;
        overlay(data, model.always());
        if (state.equals("empty")) return data;

        overlay(data, model.populated());
        if (model.roles() != null) overlay(data, model.roles().get(role));
        if (model.stages() != null) overlay(data, model.stages().get(stage));
        if (state.equals("error")) {
            data.put("errorMessage", "Check the sample data and try again.");
            overlay(data, model.error());
        }
        if (state.equals("mail-failed")) overlay(data, model.mailFailed());
        if (id != null && data.containsKey("application") && !role.equals("UNIVERSITY_ADMIN") && !stage.equals("university")) {
            selectApplication(data, view, role, id);
        }
        return data;
    }

    private static void selectApplication(Map<String, Object> data, String view, String role, long id) {
        var applications = (List<?>) MODELS.get("applications/list").populated().get("applications");
        for (Object entry : applications) {
            if (entry instanceof Map<?, ?> application && application.get("id") instanceof Number number
                    && number.longValue() == id) {
                data.put("application", application);
                if (view.equals("applications/details")) {
                    Object status = application.get("status");
                    boolean student = role.equals("STUDENT");
                    boolean accepted = "ACCEPTED".equals(status);
                    boolean pending = "PENDING".equals(status);
                    data.put("canWithdraw", student && (pending || accepted));
                    data.put("canConfirm", student && accepted);
                    data.put("canReview", role.equals("COMPANY_RECRUITER") && pending);
                }
                return;
            }
        }
        data.remove("application");
    }

    private static void overlay(Map<String, Object> data, Map<String, Object> values) {
        if (values != null) data.putAll(values);
    }
}
