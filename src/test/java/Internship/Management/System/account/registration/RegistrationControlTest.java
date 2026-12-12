package Internship.Management.System.account.registration;
import Internship.Management.System.account.*;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.*;
import java.security.SecureRandom;
import java.time.Clock;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static Internship.Management.System.account.registration.RegistrationResult.Status.*;

class RegistrationControlTest {
    private final AccountRegistry registry = mock(AccountRegistry.class);
    private final RegistrationOrganizations organizations = mock(RegistrationOrganizations.class);
    private final EmailService mail = mock(EmailService.class);
    private final VerificationTokenRepository tokens = mock(VerificationTokenRepository.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private boolean committed;
    private RegistrationControl control() {
        when(transactions.execute(any())).thenAnswer(call -> {
            Object result = ((TransactionCallback<?>) call.getArgument(0)).doInTransaction(new SimpleTransactionStatus());
            committed = true;
            return result;
        });
        when(registry.storePendingRegistration(any(),any())).thenAnswer(call -> new PendingRegistration(call.getArgument(0),"hash"));
        when(organizations.exists(any(),any())).thenReturn(true);
        when(mail.sendVerificationEmail(any(),any())).thenAnswer(call -> {
            assertTrue(committed, "SMTP must follow transaction completion");
            return DeliveryResult.SENT;
        });
        return new RegistrationControl(registry,organizations,mail,tokens,transactions,Clock.systemUTC(),new SecureRandom(),"https://ims.example/verify");
    }
    private RegistrationData data(UserType type, RegistrationContext context) {
        return new RegistrationData(type,"Ada","Lovelace","ADA@example.test","secret",null,"S01","2026","CS",context);
    }
    @Test void allFourRoleScenariosStorePendingDataAndSendSingleUseLinks() {
        var control = control();
        for (UserType type: UserType.values()) {
            var context = type==UserType.COMPANY_ADMIN ? RegistrationContext.newOrganization():RegistrationContext.existingOrganization(1L);
            assertEquals(VERIFICATION_EMAIL_SENT,control.register(data(type,context)).status());
        }
        assertEquals(VERIFICATION_EMAIL_SENT,control.register(data(UserType.UNIVERSITY_ADMIN,RegistrationContext.newOrganization())).status());
        verify(tokens,times(5)).saveAndFlush(argThat(token -> {
            String raw = token.getVerificationLink().split("token=")[1];
            assertEquals(43,raw.length());
            assertEquals(RegistrationControl.digest(raw),token.getTokenDigest());
            assertNotEquals(raw,token.getTokenDigest());
            assertEquals(TokenValidity.VALID,token.checkValidity());
            assertEquals("ada@example.test",token.getPendingRegistration().getEmail());
            assertNull(token.getPendingRegistration().getRoleFields().password());
            return true;
        }));
    }
    @Test void invalidInputAndInvalidRoleModeNeverTouchPersistence() {
        var control = control();
        assertEquals(VALIDATION_ERROR,control.register(null).status());
        assertEquals(VALIDATION_ERROR,control.register(data(UserType.COMPANY_ADMIN,RegistrationContext.existingOrganization(1L))).status());
        assertEquals(VALIDATION_ERROR,control.register(data(UserType.STUDENT,RegistrationContext.newOrganization())).status());
        verifyNoInteractions(registry,tokens,mail);
    }
    @Test void registeredAndPendingDuplicatesAreRefusedWithoutOverwrite() {
        var control=control();
        when(registry.emailExists(any())).thenReturn(true);
        assertEquals(VALIDATION_ERROR,control.register(data(UserType.COMPANY_ADMIN,RegistrationContext.newOrganization())).status());
        when(registry.emailExists(any())).thenReturn(false);
        when(registry.pendingEmailExists(any())).thenReturn(true);
        assertEquals(VALIDATION_ERROR,control.register(data(UserType.COMPANY_ADMIN,RegistrationContext.newOrganization())).status());
        verify(registry,never()).storePendingRegistration(any(),any());
        verifyNoInteractions(tokens,mail);
    }
    @Test void unavailableOrganizationCannotBeSilentlyAccepted() {
        var control=control();
        when(organizations.exists(any(),any())).thenReturn(false);
        assertEquals(VALIDATION_ERROR,control.register(data(UserType.STUDENT,RegistrationContext.existingOrganization(1L))).status());
        when(organizations.exists(any(),any())).thenThrow(new UnsupportedOperationException("M3 unavailable"));
        assertThrows(UnsupportedOperationException.class,()->control.register(data(UserType.STUDENT,RegistrationContext.existingOrganization(1L))));
        verifyNoInteractions(tokens,mail);
    }
    @Test void mailFailureRetainsPendingRequestAndToken() {
        var control=control();
        doReturn(DeliveryResult.NOT_SENT).when(mail).sendVerificationEmail(any(),any());
        assertEquals(EMAIL_NOT_SENT,control.register(data(UserType.COMPANY_ADMIN,RegistrationContext.newOrganization())).status());
        var order=inOrder(registry,tokens,mail);
        order.verify(registry).emailExists(any());
        order.verify(registry).pendingEmailExists(any());
        order.verify(registry).storePendingRegistration(any(),eq(UserType.COMPANY_ADMIN));
        order.verify(tokens).saveAndFlush(any());
        order.verify(mail).sendVerificationEmail(any(),any());
    }
}
