package Internship.Management.System.organization;

import Internship.Management.System.account.ProfileData;
import Internship.Management.System.organization.InstitutionalVerificationControl.Decision;
import Internship.Management.System.organization.InstitutionalVerificationControl.DecisionConflictException;
import Internship.Management.System.organization.InstitutionalVerificationControl.PendingRequest;
import Internship.Management.System.organization.InstitutionalVerificationControl.RequestUnavailableException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.csrf.DeferredCsrfToken;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

import static Internship.Management.System.organization.InstitutionalVerificationError.*;

@RestController
@RequestMapping(InstitutionalVerificationController.BASE_PATH)
public class InstitutionalVerificationController {
    public static final String BASE_PATH = "/api/institutional-verification";
    public static final String REQUESTS_PATH = BASE_PATH + "/requests";
    public static final String CSRF_PATH = BASE_PATH + "/csrf";
    private static final Logger LOG = LoggerFactory.getLogger(InstitutionalVerificationController.class);

    private final InstitutionalVerificationControl control;

    public InstitutionalVerificationController(InstitutionalVerificationControl control) {
        this.control = control;
    }

    @GetMapping(value = "/requests", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<PendingRequest> getPendingRequests(Principal principal) {
        return control.getPendingRequestSummaries(principal);
    }

    @GetMapping(value = "/requests/{userId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ProfileData getUserDetails(@PathVariable UUID userId, Principal principal) {
        return control.getUserDetailsById(principal, userId);
    }

    @PostMapping("/requests/{userId}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void submitDecision(@PathVariable UUID userId, @Valid @RequestBody DecisionBody body, Principal principal) {
        control.submitDecisionById(principal, userId, Decision.valueOf(body.decision()));
    }

    @GetMapping(value = "/csrf", produces = MediaType.APPLICATION_JSON_VALUE)
    public CsrfResponse csrf(HttpServletRequest request) {
        // SPA clients send the raw cookie token in the header.
        var deferred = (DeferredCsrfToken) request.getAttribute(DeferredCsrfToken.class.getName());
        var token = deferred.get();
        return new CsrfResponse(token.getHeaderName(), token.getToken());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentNotValidException.class,
            MethodArgumentTypeMismatchException.class})
    ResponseEntity<InstitutionalVerificationError.Body> invalidRequest() {
        return INVALID_REQUEST.response();
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<InstitutionalVerificationError.Body> unsupportedMediaType() {
        return UNSUPPORTED_MEDIA_TYPE.response();
    }

    @ExceptionHandler(RequestUnavailableException.class)
    ResponseEntity<InstitutionalVerificationError.Body> unavailableRequest() {
        return REQUEST_NOT_FOUND.response();
    }

    @ExceptionHandler(DecisionConflictException.class)
    ResponseEntity<InstitutionalVerificationError.Body> conflict() {
        return DECISION_CONFLICT.response();
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<InstitutionalVerificationError.Body> forbidden() {
        return FORBIDDEN.response();
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<InstitutionalVerificationError.Body> accountError(ResponseStatusException failure) {
        if (failure.getStatusCode() == HttpStatus.UNAUTHORIZED) return AUTHENTICATION_REQUIRED.response();
        if (failure.getStatusCode() == HttpStatus.FORBIDDEN) return FORBIDDEN.response();
        return internalError(failure);
    }

    @ExceptionHandler(UnsupportedOperationException.class)
    ResponseEntity<InstitutionalVerificationError.Body> dependencyUnavailable() {
        return DEPENDENCY_UNAVAILABLE.response();
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<InstitutionalVerificationError.Body> internalError(RuntimeException failure) {
        LOG.error("Institutional verification request failed", failure);
        return INTERNAL_ERROR.response();
    }

    public record DecisionBody(@NotBlank @Pattern(regexp = "ACCEPT|REJECT") String decision) { }
    public record CsrfResponse(String headerName, String token) { }
}
