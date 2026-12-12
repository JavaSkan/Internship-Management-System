package preview;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Sample MVC attributes for rendering the F1 screens without a database. */
public final class PreviewModels {
    private static final String COMPANY = "Atlas Studio";
    private static final String STUDENT = "Ines Salem";
    private static final String EMAIL = "ines@example.org";
    private static final String TITLE = "Product design intern";

    private static final Map<String, Object> OFFER = Map.of(
            "id", 1, "title", TITLE, "companyName", COMPANY, "location", "Tunis",
            "description", "Work alongside the design team to prototype accessible web interfaces.",
            "deadline", "2027-03-15", "status", "OPEN");
    private static final Map<String, Object> CV = Map.of(
            "id", 1, "fileName", "Ines-Salem-CV.pdf", "type", "CV", "currentCv", true, "canDelete", false);
    private static final Map<String, Object> PORTFOLIO = Map.of(
            "id", 2, "fileName", "Design-portfolio.pdf", "type", "SUPPORTING", "currentCv", false, "canDelete", true);
    private static final Map<String, Object> APPLICATION = Map.of(
            "id", 1, "offerTitle", TITLE, "companyName", COMPANY, "studentName", STUDENT, "status", "PENDING");
    private static final Map<String, Object> INTERNSHIP = Map.of(
            "id", 1, "offerTitle", TITLE, "companyName", COMPANY, "studentName", STUDENT,
            "status", "APPROVED", "startDate", "2027-06-01", "endDate", "2027-08-31", "applicationId", 1);
    private static final Map<String, Object> NOTIFICATION = Map.of(
            "id", 1, "title", "Application status updated", "message",
            "An internship application in your workspace has a new status.", "createdAt", "2026-12-12", "read", false);

    private PreviewModels() {
    }

    public static Map<String, Object> forView(String view, String state, String role) {
        Map<String, Object> model = new HashMap<>();
        boolean companyAdmin = "COMPANY_ADMIN".equals(role);
        boolean universityAdmin = "UNIVERSITY_ADMIN".equals(role);
        boolean recruiter = "COMPANY_RECRUITER".equals(role);
        String organizationName = universityAdmin ? "University of Tunis" : COMPANY;
        String organizationType = universityAdmin ? "University" : "Company";
        model.put("previewState", state);
        model.put("canCreateOrganization", true);
        model.put("canPublish", recruiter);
        if ("accounts/register".equals(view)) {
            model.put("universities", List.of(Map.of("id", 1, "name", "University of Tunis")));
            model.put("companies", List.of(Map.of("id", 2, "name", COMPANY)));
            model.put("registrationResult", switch (state) {
                case "error" -> Map.of("status", "VALIDATION_ERROR",
                        "errors", List.of("Email is already registered or awaiting verification"));
                case "mail-failed" -> Map.of("status", "EMAIL_NOT_SENT", "errors", List.of());
                default -> Map.of("status", "VERIFICATION_EMAIL_SENT", "errors", List.of());
            });
        }
        if ("empty".equals(state)) {
            return model;
        }

        switch (view) {
            case "accounts/register" -> model.put("formValues", Map.of(
                    "firstName", "Ines", "lastName", "Salem", "email", EMAIL,
                    "userType", "STUDENT", "organizationId", "1", "studentNumber", "2026001",
                    "academicYear", "2026–2027", "specialization", "Computer Science"));
            case "accounts/login" -> model.put("formValues", Map.of("username", EMAIL));
            case "accounts/profile" -> model.put("profile", Map.of(
                    "firstName", "Ines", "lastName", "Salem", "email", EMAIL, "phoneNumber", "+216 22 000 000"));
            case "accounts/verification-result" -> {
                model.put("verificationStatus", "verified");
                model.put("verificationMessage", "Your email address has been verified.");
            }
            case "organizations/details" -> {
                model.put("organization", Map.of("name", organizationName, "type", organizationType,
                        "description", universityAdmin ? "A university based in Tunis." : "A product design studio based in Tunis."));
                model.put("canVerifyMembers", true);
            }
            case "organizations/form" -> {
                model.put("organizationType", organizationType);
                model.put("formValues", Map.of("name", organizationName, "description",
                        universityAdmin ? "A university based in Tunis." : "A product design studio based in Tunis."));
            }
            case "organizations/member-verification" -> model.put("members", List.of(
                    universityAdmin ? Map.of("id", 1, "name", STUDENT, "email", EMAIL, "accountType", "Student")
                            : Map.of("id", 1, "name", "Sami Ben Ali", "email", "sami@example.org", "accountType", "Company recruiter")));
            case "organizations/succession" -> {
                if (companyAdmin || universityAdmin) model.put("successors", List.of(
                        Map.of("name", "Sami Ben Ali", "status", universityAdmin ? "Pending succession request" : "Eligible recruiter")));
            }
            case "notifications/list" -> model.put("notifications", List.of(NOTIFICATION));
            case "notifications/details" -> model.put("notification", NOTIFICATION);
            case "offers/list" -> model.put("offers", List.of(OFFER));
            case "offers/details" -> {
                model.put("offer", OFFER);
                model.put("canApply", "STUDENT".equals(role));
            }
            case "offers/form" -> model.put("formValues", OFFER);
            case "documents/list" -> model.put("documents", List.of(CV, PORTFOLIO));
            case "applications/submit" -> {
                model.put("offer", OFFER);
                model.put("cvs", List.of(CV));
                model.put("documents", List.of(PORTFOLIO));
                model.put("formValues", Map.of("cvId", "1", "documentIds", List.of("2")));
            }
            case "applications/list" -> model.put("applications", List.of(APPLICATION));
            case "applications/details" -> {
                model.put("application", APPLICATION);
                model.put("submittedDocuments", List.of(CV, PORTFOLIO));
                model.put("canWithdraw", "STUDENT".equals(role));
                model.put("canReview", recruiter);
            }
            case "applications/review" -> {
                model.put("application", APPLICATION);
                model.put("reviewStage", "recruiter");
            }
            case "internships/list" -> model.put("internships", List.of(INTERNSHIP));
            case "internships/details" -> model.put("internship", INTERNSHIP);
        }
        if ("error".equals(state)) {
            addErrors(view, model);
        }
        return model;
    }

    private static void addErrors(String view, Map<String, Object> model) {
        model.put("errorMessage", switch (view) {
            case "accounts/login" -> "The email address or password is incorrect.";
            case "accounts/verification-result" -> "This verification link has expired.";
            case "organizations/member-verification" -> "Another administrator has already decided this request.";
            case "applications/details" -> "This application can no longer be withdrawn.";
            case "accounts/register", "organizations/form", "offers/form", "documents/list",
                    "applications/submit", "applications/review" -> "Please check the highlighted fields.";
            default -> "The latest information could not be loaded. Please try again.";
        });
        switch (view) {
            case "accounts/register" -> model.put("fieldErrors", Map.of("email", "This email is already registered."));
            case "accounts/verification-result" -> {
                model.put("verificationStatus", "invalid");
                model.put("verificationMessage", "Request a new verification email to continue.");
                model.put("formValues", Map.of("email", EMAIL));
            }
            case "organizations/form" -> model.put("fieldErrors", Map.of("name", "This organization name is already in use."));
            case "offers/form" -> {
                Map<String, Object> values = new HashMap<>(OFFER);
                values.put("deadline", "2020-01-01");
                model.put("formValues", values);
                model.put("fieldErrors", Map.of("deadline", "Choose a future application deadline."));
            }
            case "documents/list" -> model.put("fieldErrors", Map.of("file", "Choose a PDF file to upload."));
            case "applications/submit" -> {
                model.put("formValues", Map.of("documentIds", List.of("2")));
                model.put("fieldErrors", Map.of("cvId", "Select a CV before submitting."));
            }
            case "applications/review" -> {
                model.put("formValues", Map.of("decision", "REJECT"));
                model.put("fieldErrors", Map.of("reason", "Enter the reason for this decision."));
            }
        }
    }
}
