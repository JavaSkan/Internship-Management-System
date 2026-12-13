package Internship.Management.System.organization;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

public enum InstitutionalVerificationError {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "Supply a valid applicant UUID and, for a decision, ACCEPT or REJECT."),
    AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED, "Sign in with an administrator account."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Institutional verification is unavailable to this account."),
    INVALID_CSRF_TOKEN(HttpStatus.FORBIDDEN, "A valid CSRF token is required."),
    REQUEST_NOT_FOUND(HttpStatus.NOT_FOUND, "Pending institutional verification request was not found."),
    DECISION_CONFLICT(HttpStatus.CONFLICT, "The request changed before the decision. Reload the pending requests."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Send the decision as application/json."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Institutional verification could not be completed."),
    DEPENDENCY_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Institutional verification is temporarily unavailable.");

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final HttpStatus status;
    private final String message;

    InstitutionalVerificationError(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    ResponseEntity<Body> response() {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body());
    }

    public void writeTo(HttpServletResponse response) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        JSON.writeValue(response.getOutputStream(), body());
    }

    private Body body() {
        return new Body(name(), message);
    }

    public record Body(String code, String message) { }
}
