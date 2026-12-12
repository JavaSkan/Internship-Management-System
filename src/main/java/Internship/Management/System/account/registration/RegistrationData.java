package Internship.Management.System.account.registration;

import Internship.Management.System.account.UserType;

/**
 * Transient SD01 input, not a persistent account or pending registration.
 * Common fields follow User; student fields follow Student in the class model.
 * The record layout is an implementation choice because the UML leaves this
 * payload unexpanded. Student-only fields may be null for other account types.
 * RegistrationControl validates required and role-specific fields, resolves the
 * context, and hashes the password before storing pending registration data.
 * Never persist or log this input: password contains the submitted plaintext.
 */
public record RegistrationData(
        UserType userType,
        String firstName,
        String lastName,
        String email,
        String password,
        String phoneNumber,
        String studentNumber,
        String academicYear,
        String specialization,
        RegistrationContext registrationContext
) {
    /** Avoid the record-generated representation exposing the password or profile. */
    @Override
    public String toString() {
        return "RegistrationData[userType=" + userType + ", password=[REDACTED]]";
    }
}
