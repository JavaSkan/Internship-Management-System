package Internship.Management.System.account.registration;

import Internship.Management.System.account.UserType;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class VerificationTokenTest {

    private final Clock issued = Clock.fixed(Instant.parse("2026-12-11T12:00:00Z"), ZoneOffset.UTC);

    private PendingRegistration registration() {
        return new PendingRegistration(new RegistrationData(UserType.COMPANY_ADMIN, "Ada", "Lovelace",
                "ada@example.test", "secret", null, null, null, null,
                RegistrationContext.newOrganization()), "encoded-password");
    }

    @Test
    void expiresAfterExactly24Hours() {
        VerificationToken token = new VerificationToken("digest", registration(), issued);

        assertEquals(Instant.parse("2026-12-12T12:00:00Z"), token.getExpiresAt());
        assertEquals(TokenValidity.VALID, token.checkValidity(issued));
        assertEquals(TokenValidity.VALID, token.checkValidity(
                Clock.fixed(token.getExpiresAt().minusNanos(1), ZoneOffset.UTC)));
        assertEquals(TokenValidity.EXPIRED, token.checkValidity(
                Clock.fixed(token.getExpiresAt(), ZoneOffset.UTC)));
        assertEquals(TokenValidity.EXPIRED, token.checkValidity(
                Clock.fixed(token.getExpiresAt().plusSeconds(1), ZoneOffset.UTC)));
    }

    @Test
    void invalidationIsPermanentAndPreservesFirstConsumptionTime() {
        VerificationToken token = new VerificationToken("digest", registration(), issued);
        token.invalidate(issued);
        token.invalidate(Clock.offset(issued, java.time.Duration.ofHours(1)));

        assertEquals(issued.instant(), token.getConsumedAt());
        assertEquals(TokenValidity.USED, token.checkValidity(issued));
        assertEquals(TokenValidity.USED, token.checkValidity(Clock.offset(issued, java.time.Duration.ofDays(2))));
    }

    @Test
    void malformedStateIsInvalid() {
        assertEquals(TokenValidity.INVALID, new VerificationToken().checkValidity(issued));
        assertThrows(IllegalArgumentException.class, () -> new VerificationToken(" ", registration(), issued));
        assertThrows(NullPointerException.class, () -> new VerificationToken("digest", null, issued));
    }
}
