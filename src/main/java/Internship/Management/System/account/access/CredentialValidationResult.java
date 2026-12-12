package Internship.Management.System.account.access;

import Internship.Management.System.account.AccountContext;
import java.util.Objects;
import java.util.UUID;

/** Internal validation result only; it contains no password, hash or Authentication token. */
public record CredentialValidationResult(Status status, UUID userId, AccountContext accountContext) {
    public enum Status { VALID_CREDENTIALS, INVALID_INPUT, INVALID_CREDENTIALS, EMAIL_NOT_VERIFIED }
    public CredentialValidationResult {
        Objects.requireNonNull(status);
        if(status==Status.VALID_CREDENTIALS) {
            Objects.requireNonNull(userId); Objects.requireNonNull(accountContext);
        } else if(userId!=null || accountContext!=null) throw new IllegalArgumentException("Failures must not disclose account details");
    }
    public static CredentialValidationResult failure(Status status) { return new CredentialValidationResult(status,null,null); }
    @Override public String toString() { return "CredentialValidationResult[status="+status+"]"; }
}
