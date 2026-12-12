package Internship.Management.System.account.registration;

import java.util.Objects;

/** Typed result for the UML's otherwise unexpanded token-and-registration pair. */
public record TokenAndRegistration(VerificationToken token, PendingRegistration registration) {
    public TokenAndRegistration {
        Objects.requireNonNull(token, "Token is required");
        Objects.requireNonNull(registration, "Pending registration is required");
        if (token.getPendingRegistration() != registration) {
            throw new IllegalArgumentException("Token must belong to the returned pending registration");
        }
    }

    @Override
    public String toString() {
        return "TokenAndRegistration[verification data redacted]";
    }
}
