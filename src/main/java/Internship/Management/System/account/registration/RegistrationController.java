package Internship.Management.System.account.registration;

import Internship.Management.System.account.UserType;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.util.List;
import java.util.Map;

/** SD01 presentation adapter. Views and browser interaction are exclusively M2-owned. */
@RestController
@RequestMapping({"/accounts/register", "/api/registration"})
public class RegistrationController {
    private final RegistrationControl control;
    private final VerificationControl verification;
    public RegistrationController(RegistrationControl control, VerificationControl verification) {
        this.control = control;
        this.verification = verification;
    }

    @GetMapping
    public ResponseEntity<Void> showForm() {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create("/accounts/register.html")).build();
    }

    @GetMapping("/universities")
    public List<RegistrationOrganizations.Option> universities() {
        return control.listUniversitiesForRegistration();
    }

    @GetMapping("/companies")
    public List<RegistrationOrganizations.Option> companies() {
        return control.listCompaniesForRegistration();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public RegistrationResult registerJson(@RequestBody RegistrationData data) {
        return control.register(data);
    }

    @GetMapping("/verify")
    public ResponseEntity<Void> verificationPage(@RequestParam(required = false) String token) {
        return VerificationController.verificationPage(token);
    }

    @PostMapping(value = "/verify", consumes = MediaType.APPLICATION_JSON_VALUE)
    public VerificationResult verify(@RequestBody Map<String, String> body) {
        return verification.verifyEmail(body.get("token"));
    }

    @ExceptionHandler(SmtpEmailService.DeliveryFailure.class)
    public ResponseEntity<ProblemDetail> smtpFailure(SmtpEmailService.DeliveryFailure failure) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, failure.getMessage()));
    }

    @PostMapping(value = "/resend", consumes = MediaType.APPLICATION_JSON_VALUE)
    public DeliveryResult resend(@RequestBody Map<String, String> body) {
        return verification.resendVerificationEmail(body.get("email"));
    }

    @GetMapping(value = "/options", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<RegistrationOrganizations.Option> organizationOptions(@RequestParam UserType userType,
            @RequestParam RegistrationContext.OrganizationMode organizationMode) {
        control.selectOrganizationMode(userType, organizationMode);
        if (organizationMode == RegistrationContext.OrganizationMode.NEW_ORGANIZATION) return List.of();
        return userType == UserType.COMPANY_RECRUITER
                ? control.listCompaniesForRegistration() : control.listUniversitiesForRegistration();
    }

    @ExceptionHandler(UnsupportedOperationException.class)
    public ResponseEntity<Map<String, String>> unavailableOptions() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", "Organization options are temporarily unavailable."));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalidSelection() {
        return ResponseEntity.badRequest().body(Map.of("error", "Invalid account type or organization mode."));
    }
}
