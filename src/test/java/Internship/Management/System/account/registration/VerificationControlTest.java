package Internship.Management.System.account.registration;
import Internship.Management.System.account.*;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.TransactionDefinition;
import java.time.*;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static Internship.Management.System.account.registration.VerificationResult.Status.*;

class VerificationControlTest {
    static class Transactions extends AbstractPlatformTransactionManager {
        int commits, rollbacks;
        protected Object doGetTransaction() { return new Object(); }
        protected void doBegin(Object tx, TransactionDefinition definition) { }
        protected void doCommit(DefaultTransactionStatus status) { commits++; }
        protected void doRollback(DefaultTransactionStatus status) { rollbacks++; }
    }
    final AccountRegistry registry=mock(AccountRegistry.class);
    final VerificationTokenRepository repository=mock(VerificationTokenRepository.class);
    final Transactions transactions=new Transactions();
    final Clock now=Clock.fixed(Instant.parse("2026-12-12T12:00:00Z"),ZoneOffset.UTC);
    final VerificationControl control=new VerificationControl(registry,repository,now,transactions);
    PendingRegistration seed(boolean existing) {
        var registration=new PendingRegistration(new RegistrationData(existing?UserType.UNIVERSITY_ADMIN:UserType.COMPANY_ADMIN,
                "Ada","Lovelace","ada@example.test",null,null,null,null,null,
                existing?RegistrationContext.existingOrganization(1L):RegistrationContext.newOrganization()),"hash");
        return registration;
    }
    VerificationToken setup(boolean existing, Clock issued) {
        var registration=seed(existing);
        var token=spy(new VerificationToken("digest",registration,issued));
        var pair = new TokenAndRegistration(token, registration);
        when(registry.findTokenAndRegistrationForUpdate("raw")).thenReturn(Optional.of(pair));
        User account = existing ? mock(UniversityAdmin.class) : mock(CompanyAdmin.class);
        when(account.getRegistrationContext()).thenReturn(registration.getOrganizationContext());
        when(account.getUserType()).thenReturn(registration.getConcreteType());
        when(registry.createAccount(registration, registration.getConcreteType())).thenReturn(account);
        if (existing) when(registry.recordSuccessionRequest((UniversityAdmin) account))
                .thenThrow(new UnsupportedOperationException("M3 request persistence unavailable"));
        return token;
    }
    @Test void missingLinkStopsBeforeOtherMessages() {
        when(registry.findTokenAndRegistrationForUpdate(null)).thenReturn(Optional.empty());
        assertEquals(INVALID_LINK,control.verifyEmail(null).status());
        verify(registry,never()).emailExists(any());
        verifyNoInteractions(repository);
    }
    @Test void emailAlreadyRegisteredTakesPriorityOverExpiredAndUsedBranches() {
        var token=setup(false,Clock.offset(now,Duration.ofDays(-2)));
        when(registry.emailExists(any())).thenReturn(true);
        assertEquals(ALREADY_REGISTERED,control.verifyEmail("raw").status());
        token.invalidate(now);
        assertEquals(ALREADY_REGISTERED,control.verifyEmail("raw").status());
        verify(registry,never()).createAccount(any(),any());
    }
    @Test void expiredLinkDoesNotCreateOrConsume() {
        var token=setup(false,Clock.offset(now,Duration.ofHours(-24)));
        assertEquals(EXPIRED_LINK,control.verifyEmail("raw").status());
        assertNull(token.getConsumedAt());
        verify(registry,never()).createAccount(any(),any());
    }
    @Test void usedAndMalformedTokensAreInvalidLinks() {
        var token=setup(false,now); token.invalidate(now);
        assertEquals(INVALID_LINK,control.verifyEmail("raw").status());
        doReturn(TokenValidity.INVALID).when(token).checkValidity(now);
        assertEquals(INVALID_LINK,control.verifyEmail("raw").status());
        verify(registry,never()).createAccount(any(),any());
    }
    @Test void successPreservesSD02MessageOrderingAndCommitsBeforeReturning() {
        var token=setup(false,now);
        assertEquals(VERIFICATION_SUCCESSFUL,control.verifyEmail("raw").status());
        var order=inOrder(registry,token,repository);
        order.verify(registry).findTokenAndRegistrationForUpdate("raw");
        order.verify(token).checkValidity(now);
        order.verify(registry).emailExists("ada@example.test");
        order.verify(registry).createAccount(token.getPendingRegistration(),UserType.COMPANY_ADMIN);
        order.verify(token).invalidate(now);
        order.verify(repository).flush();
        assertEquals(1,transactions.commits); assertEquals(0,transactions.rollbacks);
    }
    @Test void deferredRequestsRollBackInsteadOfReportingIncompleteSuccess() {
        setup(true,now);
        assertEquals(DEPENDENCY_UNAVAILABLE,control.verifyEmail("raw").status());
        assertEquals(1,transactions.rollbacks); assertEquals(0,transactions.commits);
    }
    @Test void creationAndFlushFailuresRollBackAndNeverReportSuccess() {
        var token=setup(false,now);
        when(registry.createAccount(any(),any())).thenThrow(new IllegalStateException("failed"));
        assertThrows(IllegalStateException.class,()->control.verifyEmail("raw"));
        assertNull(token.getConsumedAt());
        assertEquals(1,transactions.rollbacks);
    }
    @Test void lockingFailureIsRetryableAndDoesNotCreateAccount() {
        when(registry.findTokenAndRegistrationForUpdate(any())).thenThrow(new org.springframework.dao.CannotAcquireLockException("busy"));
        assertEquals(RETRY_REQUIRED,control.verifyEmail("raw").status());
        verify(registry,never()).createAccount(any(),any());
    }
    @Test void consumptionFlushFailureRollsBackAccountCreation() {
        setup(false,now);
        doThrow(new IllegalStateException("flush failed")).when(repository).flush();
        assertThrows(IllegalStateException.class,()->control.verifyEmail("raw"));
        assertEquals(1,transactions.rollbacks); assertEquals(0,transactions.commits);
    }
}
