package Internship.Management.System.account.registration;

/** Internal service result only; no credentials, token, account or frontend endpoint. */
public record VerificationResult(Status status) {
    public enum Status {
        INVALID_LINK, ALREADY_REGISTERED, EXPIRED_LINK, VERIFICATION_SUCCESSFUL,
        DEPENDENCY_UNAVAILABLE, RETRY_REQUIRED
    }
}
