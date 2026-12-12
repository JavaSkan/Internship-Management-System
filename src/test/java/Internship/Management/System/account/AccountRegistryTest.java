package Internship.Management.System.account;
import Internship.Management.System.account.registration.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class AccountRegistryTest {
    @Test void lookupUsesRegisteredAccountsAndCanonicalEmailOnly() {
        var users=mock(UserRepository.class);
        var pending=mock(PendingRegistrationRepository.class);
        var entities=mock(EntityManager.class);
        var tokens=mock(VerificationTokenRepository.class);
        var registry=new AccountRegistry(users,pending,mock(org.springframework.security.crypto.password.PasswordEncoder.class),entities,tokens,mock(RegistrationOrganizations.class));
        assertTrue(registry.findByEmail(null).isEmpty()); assertTrue(registry.findByEmail(" ").isEmpty());
        verifyNoInteractions(users);
        when(users.findByEmailIgnoreCase("ada@example.test")).thenReturn(java.util.Optional.empty());
        assertTrue(registry.findByEmail(" ADA@example.test ").isEmpty());
        verify(users).findByEmailIgnoreCase("ada@example.test");
        verifyNoInteractions(pending,entities,tokens);
    }
    @Test void hashesPasswordAndInsertsPendingDataWithoutCreatingUser() {
        var users=mock(UserRepository.class);
        var entities=mock(EntityManager.class);
        var encoder=PasswordEncoderFactories.createDelegatingPasswordEncoder();
        var registry=new AccountRegistry(users,mock(PendingRegistrationRepository.class),encoder,entities,mock(VerificationTokenRepository.class),mock(RegistrationOrganizations.class));
        var data=new RegistrationData(UserType.COMPANY_ADMIN,"Ada","Lovelace","ada@example.test","secret",null,null,null,null,RegistrationContext.newOrganization());
        var pending=registry.storePendingRegistration(data,UserType.COMPANY_ADMIN);
        assertTrue(encoder.matches("secret",pending.getPasswordHash()));
        assertNull(pending.getRoleFields().password());
        verify(entities).persist(pending);
        verifyNoInteractions(users);
        assertThrows(IllegalArgumentException.class,()->registry.storePendingRegistration(data,UserType.STUDENT));
    }
}
