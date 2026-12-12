package Internship.Management.System.account;

import Internship.Management.System.account.registration.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.time.*;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountRegistryTokenLookupTest {
    private final UserRepository users = mock(UserRepository.class);
    private final PendingRegistrationRepository pending = mock(PendingRegistrationRepository.class);
    private final VerificationTokenRepository tokens = mock(VerificationTokenRepository.class);
    private final EntityManager entities = mock(EntityManager.class);
    private final AccountRegistry registry = new AccountRegistry(users,pending,mock(PasswordEncoder.class),entities,tokens,mock(RegistrationOrganizations.class));
    private final String raw = "A".repeat(43);
    private final Clock issued = Clock.fixed(Instant.parse("2026-12-12T12:00:00Z"),ZoneOffset.UTC);
    private PendingRegistration registration() {
        return new PendingRegistration(new RegistrationData(UserType.COMPANY_ADMIN,"Ada","Lovelace","ada@example.test",
                "secret",null,null,null,null,RegistrationContext.newOrganization()),"existing-hash");
    }
    @Test void malformedInputIsNotQueriedOrNormalizedIntoAnotherToken() {
        for (String input : new String[]{null,""," ","x",raw+"A",raw+" "," "+raw,"+".repeat(43),"a".repeat(64)})
            assertTrue(registry.findTokenAndRegistration(input).isEmpty());
        verifyNoInteractions(tokens,users,pending,entities);
    }
    @Test void unknownTokenReturnsNotFound() {
        when(tokens.findByTokenDigest(any())).thenReturn(Optional.empty());
        assertTrue(registry.findTokenAndRegistration(raw).isEmpty());
        verify(tokens).findByTokenDigest(RegistrationControl.digest(raw));
    }
    @Test void validTokenAndItsRegistrationAreReturnedWithoutConsumption() {
        var registration=registration();
        var token=new VerificationToken(RegistrationControl.digest(raw),registration,issued);
        when(tokens.findByTokenDigest(RegistrationControl.digest(raw))).thenReturn(Optional.of(token));
        var result=registry.findTokenAndRegistration(raw).orElseThrow();
        assertSame(token,result.token());
        assertSame(registration,result.registration());
        assertEquals(TokenValidity.VALID,result.token().checkValidity(issued));
        assertNull(token.getConsumedAt());
        assertFalse(result.toString().contains(registration.getEmail()));
        verifyNoInteractions(users,pending,entities);
        verify(tokens,never()).save(any());
    }
    @Test void expiredAndConsumedTokensRemainAvailableForTheControlsAlternativeBranches() {
        var token=new VerificationToken(RegistrationControl.digest(raw),registration(),issued);
        when(tokens.findByTokenDigest(any())).thenReturn(Optional.of(token));
        var expiry=Clock.fixed(token.getExpiresAt(),ZoneOffset.UTC);
        assertEquals(TokenValidity.EXPIRED,registry.findTokenAndRegistration(raw).orElseThrow().token().checkValidity(expiry));
        token.invalidate(issued);
        assertEquals(TokenValidity.USED,registry.findTokenAndRegistration(raw).orElseThrow().token().checkValidity(expiry));
        assertEquals(issued.instant(),token.getConsumedAt());
    }
    @Test void missingRegistrationIsNotAUsableLookupResult() {
        var orphan=mock(VerificationToken.class);
        when(tokens.findByTokenDigest(any())).thenReturn(Optional.of(orphan));
        assertTrue(registry.findTokenAndRegistration(raw).isEmpty());
    }
    @Test void emailExistsChecksRegisteredAccountsOnlyAndTrimsInput() {
        assertFalse(registry.emailExists(null));
        assertFalse(registry.emailExists(" "));
        verifyNoInteractions(users);
        when(users.existsByEmailIgnoreCase("ADA@example.test")).thenReturn(true);
        assertTrue(registry.emailExists(" ADA@example.test "));
        assertFalse(registry.emailExists("unknown@example.test"));
        verifyNoInteractions(pending,tokens,entities);
    }
    @Test void resultCannotPairATokenWithSomeOtherRegistration() {
        var token=new VerificationToken("digest",registration(),issued);
        assertThrows(IllegalArgumentException.class,()->new TokenAndRegistration(token,registration()));
    }
}
