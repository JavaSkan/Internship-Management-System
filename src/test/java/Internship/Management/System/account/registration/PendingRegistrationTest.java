package Internship.Management.System.account.registration;

import Internship.Management.System.account.UserType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PendingRegistrationTest {

    @Test
    void retainsStudentInputAndHashWithoutRetainingPlaintextPassword() {
        RegistrationContext context = RegistrationContext.existingOrganization(7L);
        RegistrationData input = new RegistrationData(UserType.STUDENT, "Ada", "Lovelace",
                "ada@example.test", "submitted-secret", "12345", "S01", "2026", "CS", context);

        PendingRegistration pending = new PendingRegistration(input, "encoded-password");

        assertEquals(input.email(), pending.getEmail());
        assertEquals(UserType.STUDENT, pending.getConcreteType());
        assertEquals("encoded-password", pending.getPasswordHash());
        assertEquals(context, pending.getOrganizationContext());
        assertEquals(new RegistrationData(UserType.STUDENT, "Ada", "Lovelace",
                "ada@example.test", null, "12345", "S01", "2026", "CS", context), pending.getRoleFields());
    }

    @Test
    void retainsNewOrganizationContextWithoutAnOrganizationId() {
        RegistrationContext context = RegistrationContext.newOrganization();
        RegistrationData input = new RegistrationData(UserType.COMPANY_ADMIN, "Ada", "Lovelace",
                "admin@example.test", "submitted-secret", null, null, null, null, context);

        PendingRegistration pending = new PendingRegistration(input, "encoded-password");

        assertEquals(context, pending.getOrganizationContext());
        assertNull(pending.getRoleFields().password());
        assertNull(pending.getRoleFields().studentNumber());
    }

    @Test
    void refusesMissingHashInsteadOfFallingBackToSubmittedPassword() {
        RegistrationData input = new RegistrationData(UserType.COMPANY_ADMIN, "Ada", "Lovelace",
                "admin@example.test", "submitted-secret", null, null, null, null,
                RegistrationContext.newOrganization());

        assertThrows(NullPointerException.class, () -> new PendingRegistration(input, null));
        assertThrows(IllegalArgumentException.class, () -> new PendingRegistration(input, " "));
    }

    @Test
    void invalidatesAllPreviousLinksWhileReplacementRemainsValid() {
        RegistrationData input = new RegistrationData(UserType.COMPANY_ADMIN, "Ada", "Lovelace",
                "admin@example.test", "submitted-secret", null, null, null, null,
                RegistrationContext.newOrganization());

        PendingRegistration pending = new PendingRegistration(input, "encoded-password");

        VerificationToken first = new VerificationToken("first-digest", pending);
        VerificationToken second = new VerificationToken("second-digest", pending);
        pending.invalidatePreviousTokens();
        pending.invalidatePreviousTokens();
        VerificationToken replacement = new VerificationToken("replacement-digest", pending);

        assertEquals(TokenValidity.USED, first.checkValidity());
        assertEquals(TokenValidity.USED, second.checkValidity());
        assertEquals(TokenValidity.VALID, replacement.checkValidity());
        assertEquals(3, pending.getVerificationTokens().size());
        assertSame(pending, replacement.getPendingRegistration());
        assertThrows(UnsupportedOperationException.class, () -> pending.getVerificationTokens().clear());
    }

    @Test
    void invalidatingAnEmptyRegistrationIsAllowed() {
        RegistrationData input = new RegistrationData(UserType.COMPANY_ADMIN, "Ada", "Lovelace",
                "admin@example.test", "submitted-secret", null, null, null, null,
                RegistrationContext.newOrganization());

        assertDoesNotThrow(new PendingRegistration(input, "encoded-password")::invalidatePreviousTokens);
    }
}
