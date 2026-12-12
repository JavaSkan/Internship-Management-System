package Internship.Management.System.account.registration;
import java.util.List;
public record RegistrationResult(Status status, List<String> errors) {
    public RegistrationResult { errors = List.copyOf(errors); }
    public enum Status { VALIDATION_ERROR, VERIFICATION_EMAIL_SENT, EMAIL_NOT_SENT }
}
