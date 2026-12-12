package Internship.Management.System.account;

import Internship.Management.System.account.registration.*;
import Internship.Management.System.organization.*;
import Internship.Management.System.organization.succession.SuccessionStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountCreationTest {
    private static final String HASH = PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("original-secret");
    private final UserRepository users = mock(UserRepository.class);
    private final EntityManager entities = mock(EntityManager.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final VerificationTokenRepository tokens = mock(VerificationTokenRepository.class);
    private final RegistrationOrganizations organizations = mock(RegistrationOrganizations.class);
    private final AccountRegistry registry = new AccountRegistry(users,mock(PendingRegistrationRepository.class),encoder,entities,tokens,organizations);
    private final Company company = new Company(new Internship.Management.System.organization.OrganizationPageData("Company", null, null, null, null, null, null));
    private final University university = new University(new Internship.Management.System.organization.OrganizationPageData("University", null, null, null, null, null, null));

    private PendingRegistration pending(UserType type, boolean existing) {
        return new PendingRegistration(new RegistrationData(type,"Ada","Lovelace","ADA@example.test",null,"123",
                type==UserType.STUDENT?"S01":null,type==UserType.STUDENT?"2026":null,type==UserType.STUDENT?"CS":null,
                existing?RegistrationContext.existingOrganization(42L):RegistrationContext.newOrganization()),HASH);
    }
    @Test void constructsEveryConcreteTypeFromPendingHashWithoutEncodingAgain() {
        when(organizations.findCompany(42L)).thenReturn(company);
        when(organizations.findUniversity(42L)).thenReturn(university);
        for (UserType type:UserType.values()) {
            var pending=pending(type,type==UserType.STUDENT || type==UserType.COMPANY_RECRUITER);
            User account=registry.createAccount(pending,type);
            assertEquals(type,account.getUserType());
            assertTrue(account.getEmailVerified());
            assertEquals(AccountStatus.PENDING,account.getAccountStatus());
            assertFalse(account.isActive());
            assertEquals(HASH,account.getPasswordHash());
            assertTrue(account.verifyPassword("original-secret"));
            assertEquals("ada@example.test",account.getEmail());
            assertEquals("Ada",account.getFirstName());
            assertEquals("123",account.getPhoneNumber());
            assertEquals(pending.getOrganizationContext(),account.getRegistrationContext());
            assertNotNull(account.getUserId());
            assertNotNull(account.getCreatedAt());
            switch(type) {
                case STUDENT -> {
                    Student student=assertInstanceOf(Student.class,account);
                    assertSame(university,student.getUniversity());
                    assertEquals("S01",student.getStudentNumber());
                    assertEquals("2026",student.getAcademicYear());
                    assertEquals("CS",student.getSpecialization());
                }
                case COMPANY_RECRUITER -> assertSame(company,assertInstanceOf(CompanyRecruiter.class,account).getCompany());
                case COMPANY_ADMIN -> assertNull(assertInstanceOf(CompanyAdmin.class,account).getCompany());
                case UNIVERSITY_ADMIN -> {
                    var admin=assertInstanceOf(UniversityAdmin.class,account);
                    assertNull(admin.getUniversity()); assertNull(admin.getSuccessionStatus());
                }
            }
            verify(entities).persist(account);
            assertEquals(HASH,pending.getPasswordHash());
            assertTrue(pending.getVerificationTokens().isEmpty());
        }
        verify(entities,times(4)).flush();
        verifyNoInteractions(encoder,tokens);
        verify(users,never()).save(any());
    }
    @Test void existingUniversityCandidateIsPendingAndDoesNotBecomeIncumbent() {
        when(organizations.findUniversity(42L)).thenReturn(university);
        var account=(UniversityAdmin)registry.createAccount(pending(UserType.UNIVERSITY_ADMIN,true),UserType.UNIVERSITY_ADMIN);
        assertEquals(SuccessionStatus.PENDING,account.getSuccessionStatus());
        assertEquals(AccountStatus.PENDING,account.getAccountStatus());
        assertNull(account.getUniversity());
        assertEquals(42L,account.getRegistrationContext().organizationId());
        assertTrue(account.getEmailVerified());
        assertFalse(account.isActive());
    }
    @Test void duplicateEmailAndWrongTypeCannotCreateAnAccount() {
        var pending=pending(UserType.COMPANY_ADMIN,false);
        when(users.existsByEmailIgnoreCase("ada@example.test")).thenReturn(true);
        assertThrows(DuplicateKeyException.class,()->registry.createAccount(pending,UserType.COMPANY_ADMIN));
        assertThrows(IllegalArgumentException.class,()->registry.createAccount(pending,UserType.STUDENT));
        verifyNoInteractions(entities,organizations,encoder,tokens);
    }
    @Test void invalidRegistrationModesAreRefusedBeforeWriting() {
        assertThrows(IllegalArgumentException.class,()->registry.createAccount(pending(UserType.COMPANY_ADMIN,true),UserType.COMPANY_ADMIN));
        assertThrows(IllegalArgumentException.class,()->registry.createAccount(pending(UserType.STUDENT,false),UserType.STUDENT));
        assertThrows(IllegalArgumentException.class,()->registry.createAccount(pending(UserType.COMPANY_RECRUITER,false),UserType.COMPANY_RECRUITER));
        verifyNoInteractions(entities,organizations);
    }
    @Test void unavailableOrDeletedOrganizationsNeverProduceFabricatedAccounts() {
        when(organizations.findUniversity(42L)).thenThrow(new UnsupportedOperationException("M3 unavailable"));
        assertThrows(UnsupportedOperationException.class,()->registry.createAccount(pending(UserType.STUDENT,true),UserType.STUDENT));
        when(organizations.findCompany(42L)).thenReturn(null);
        assertThrows(NullPointerException.class,()->registry.createAccount(pending(UserType.COMPANY_RECRUITER,true),UserType.COMPANY_RECRUITER));
        verifyNoInteractions(entities);
    }
    @Test void mappedMembershipsAllowRealAccountCreation() {
        when(organizations.findUniversity(42L)).thenReturn(university);
        when(organizations.findCompany(42L)).thenReturn(company);
        var student = (Student) registry.createAccount(pending(UserType.STUDENT, true), UserType.STUDENT);
        var recruiter = (CompanyRecruiter) registry.createAccount(pending(UserType.COMPANY_RECRUITER, true), UserType.COMPANY_RECRUITER);
        assertSame(university, student.getUniversity());
        assertSame(company, recruiter.getCompany());
        verify(entities,times(2)).flush();
    }
    @Test void databaseUniquenessFailureIsPropagatedInsteadOfReturningSuccess() {
        doThrow(new jakarta.persistence.PersistenceException("unique email constraint")).when(entities).flush();
        assertThrows(jakarta.persistence.PersistenceException.class,()->registry.createAccount(pending(UserType.COMPANY_ADMIN,false),UserType.COMPANY_ADMIN));
    }
}
