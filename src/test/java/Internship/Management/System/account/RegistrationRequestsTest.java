package Internship.Management.System.account;

import Internship.Management.System.account.registration.*;
import Internship.Management.System.organization.*;
import Internship.Management.System.organization.succession.*;
import Internship.Management.System.notification.INotificationManagement;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.*;
import java.time.Clock;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static Internship.Management.System.account.registration.VerificationResult.Status.*;

/** Isolated doubles intentionally do not pretend to persist M3/M5 entities. */
class RegistrationRequestsTest {
    static class Transactions extends AbstractPlatformTransactionManager {
        int commits,rollbacks;
        protected Object doGetTransaction() { return new Object(); }
        protected void doBegin(Object tx,TransactionDefinition definition) { }
        protected void doCommit(DefaultTransactionStatus status) { commits++; }
        protected void doRollback(DefaultTransactionStatus status) { rollbacks++; }
    }
    static final String HASH=PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("secret");
    final Company company=new Company(new Internship.Management.System.organization.OrganizationPageData("Company", null, null, null, null, null, null)); final University university=new University(new Internship.Management.System.organization.OrganizationPageData("University", null, null, null, null, null, null));
    final EntityManager entities=mock(EntityManager.class);
    final IOrganizationManagement organizations=mock(IOrganizationManagement.class);
    final INotificationManagement notifications=mock(INotificationManagement.class);
    final VerificationTokenRepository tokens=mock(VerificationTokenRepository.class);
    final PendingRegistrationRepository pendingRepository=mock(PendingRegistrationRepository.class);
    final Transactions transactions=new Transactions();
    final AccountRegistry registry=new AccountRegistry(mock(UserRepository.class),pendingRepository,
            PasswordEncoderFactories.createDelegatingPasswordEncoder(),entities,tokens,organizations);
    final VerificationControl control=new VerificationControl(registry,tokens,Clock.systemUTC(),transactions);
    final UniversityAdmin universityReviewer=new UniversityAdmin(new ProfileData("Uni","Admin","uni@example.test",null),HASH,true,university);
    final CompanyAdmin companyReviewer=new CompanyAdmin(new ProfileData("Company","Admin","company@example.test",null),HASH,true,company);
    RegistrationRequestsTest() {
        universityReviewer.setAccountStatus(AccountStatus.ACTIVE); companyReviewer.setAccountStatus(AccountStatus.ACTIVE);
        when(organizations.findCompany(1L)).thenReturn(company);
        when(organizations.findUniversity(1L)).thenReturn(university);
        when(organizations.getCompanyAdministrator(1L)).thenReturn(companyReviewer);
        when(organizations.getUniversityAdministrator(1L)).thenReturn(universityReviewer);
        control.setNotificationManagement(notifications);
    }
    PendingRegistration pending(UserType type,boolean existing) {
        return new PendingRegistration(new RegistrationData(type,"Ada","Lovelace","ada@example.test",null,null,
                "S01","2026","CS",existing?RegistrationContext.existingOrganization(1L):RegistrationContext.newOrganization()),HASH);
    }
    VerificationToken link(PendingRegistration pending) {
        var token=new VerificationToken("digest",pending);
        when(tokens.findRegistrationEmailByTokenDigest(any())).thenReturn(Optional.of(pending.getEmail()));
        when(pendingRepository.findForUpdate(pending.getEmail())).thenReturn(Optional.of(pending));
        when(tokens.findForVerification(any())).thenReturn(Optional.of(token));
        return token;
    }
    @Test void allFiveContextsRouteToTheRequiredRequestAndAdministrator() {
        for (UserType role:UserType.values()) {
            boolean existing=role!=UserType.COMPANY_ADMIN;
            var token=link(pending(role,existing));
            assertEquals(VERIFICATION_SUCCESSFUL,control.verifyEmail("A".repeat(43)).status());
            assertNotNull(token.getConsumedAt());
        }
        link(pending(UserType.UNIVERSITY_ADMIN,false));
        assertEquals(VERIFICATION_SUCCESSFUL,control.verifyEmail("A".repeat(43)).status());
        var payloads=ArgumentCaptor.forClass(Object.class);
        verify(notifications,times(2)).notifyUser(eq(universityReviewer),eq(Internship.Management.System.notification.NotificationEvent.REQUEST_SUBMITTED),payloads.capture());
        verify(notifications).notifyUser(eq(companyReviewer),eq(Internship.Management.System.notification.NotificationEvent.REQUEST_SUBMITTED),payloads.capture());
        assertEquals(3,payloads.getAllValues().size());
        for (Object payload:payloads.getAllValues()) {
            var details=assertInstanceOf(RequestSubmitted.class,payload);
            assertNotNull(details.requestId()); assertNotNull(details.applicantId()); assertEquals(1L,details.organizationId());
        }
        verify(entities,times(2)).persist(any(InstitutionalReviewRequest.class));
        verify(entities).persist(any(SuccessionRequest.class));
        assertEquals(5,transactions.commits);
    }
    @Test void successionRecordRetainsCandidateTargetAndPendingStateWithoutGrantingAuthority() {
        var candidate=(UniversityAdmin)registry.createAccount(pending(UserType.UNIVERSITY_ADMIN,true),UserType.UNIVERSITY_ADMIN);
        var request=control.submitSuccessionRequest(candidate);
        assertSame(candidate,request.getCandidate()); assertSame(university,request.getUniversity());
        assertEquals(SuccessionStatus.PENDING,request.getStatus()); assertEquals(1L,request.getUniversityId());
        assertNull(candidate.getUniversity()); assertEquals(AccountStatus.PENDING,candidate.getAccountStatus());
        request.accept();
        assertEquals(SuccessionStatus.ACCEPTED,request.getStatus());
        assertThrows(IllegalStateException.class,request::reject);
    }
    @Test void unavailableNotificationRollsBackInsteadOfSilentlyDroppingTheRequest() {
        var token=link(pending(UserType.UNIVERSITY_ADMIN,true));
        doThrow(new UnsupportedOperationException("M5 unavailable")).when(notifications).notifyUser(any(),any(),any());
        assertEquals(DEPENDENCY_UNAVAILABLE,control.verifyEmail("A".repeat(43)).status());
        assertEquals(1,transactions.rollbacks); assertEquals(0,transactions.commits);
        verify(entities).persist(any(SuccessionRequest.class));
    }
    @Test void missingInactiveAndCandidateAdministratorsCannotReceiveRequests() {
        var account=registry.createAccount(pending(UserType.STUDENT,true),UserType.STUDENT);
        when(organizations.getUniversityAdministrator(1L)).thenReturn(null);
        assertThrows(UnsupportedOperationException.class,()->registry.recordInstitutionalReviewRequest(account));
        universityReviewer.setAccountStatus(AccountStatus.PENDING);
        when(organizations.getUniversityAdministrator(1L)).thenReturn(universityReviewer);
        assertThrows(UnsupportedOperationException.class,()->registry.recordInstitutionalReviewRequest(account));
        var candidate=new UniversityAdmin(new ProfileData("Pending","Candidate","candidate@example.test",null),HASH,true);
        candidate.setAccountStatus(AccountStatus.ACTIVE);
        when(organizations.getUniversityAdministrator(1L)).thenReturn(candidate);
        assertThrows(UnsupportedOperationException.class,()->registry.recordInstitutionalReviewRequest(account));
        verify(entities,never()).persist(any(InstitutionalReviewRequest.class));
    }
    @Test void creationOfANewOrganizationRequiresNeitherRequestNorNotification() {
        link(pending(UserType.COMPANY_ADMIN,false));
        assertEquals(VERIFICATION_SUCCESSFUL,control.verifyEmail("A".repeat(43)).status());
        verifyNoInteractions(organizations,notifications);
        verify(entities,never()).persist(any(InstitutionalReviewRequest.class));
        verify(entities,never()).persist(any(SuccessionRequest.class));
    }
    @Test void contextValidationRejectsMissingOrContradictoryProvenance() {
        var missing=mock(Student.class);
        assertThrows(NullPointerException.class,()->control.determineRegistrationContext(missing));
        when(missing.getRegistrationContext()).thenReturn(RegistrationContext.newOrganization());
        when(missing.getUserType()).thenReturn(UserType.STUDENT);
        assertThrows(IllegalArgumentException.class,()->control.determineRegistrationContext(missing));
    }
}
