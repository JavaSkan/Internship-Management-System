package Internship.Management.System.account;

import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.notification.INotificationManagement.OfferEvent;
import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.offer.OfferObserver;
import Internship.Management.System.organization.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import java.lang.reflect.Modifier;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class DomainPatternTest {
    private static final ProfileData PROFILE = new ProfileData("Ada", "Lovelace", "ada@example.test", null);
    private static final String HASH = PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("secret");
    private static final OrganizationPageData PAGE = new OrganizationPageData("Org", null, null, null, null, null, null);

    @Test void factoryTemplateDynamicallyDispatchesToProtectedProductCreator() throws Exception {
        class TestAdmin extends CompanyAdmin {
            boolean invoked;
            TestAdmin() { super(PROFILE, HASH, true); }
            @Override protected Company createOrganization(OrganizationPageData data) { invoked = true; return new Company(); }
        }
        TestAdmin admin = new TestAdmin();
        assertInstanceOf(Company.class, admin.createOrganizationPage(PAGE));
        assertTrue(admin.invoked);
        var creator = Administrator.class.getDeclaredMethod("createOrganization", OrganizationPageData.class);
        assertTrue(Modifier.isAbstract(creator.getModifiers()));
        assertTrue(Modifier.isProtected(creator.getModifiers()));
        assertEquals(Company.class, CompanyAdmin.class.getDeclaredMethod("createOrganization", OrganizationPageData.class).getReturnType());
        assertEquals(University.class, UniversityAdmin.class.getDeclaredMethod("createOrganization", OrganizationPageData.class).getReturnType());
    }
    @Test void factoryRefusesInvalidContextAndReportsMissingM3ProductImplementation() {
        assertThrows(IllegalStateException.class, () -> new CompanyAdmin(PROFILE, HASH, false).createOrganizationPage(PAGE));
        assertThrows(IllegalStateException.class, () -> new CompanyAdmin(PROFILE, HASH, true, new Company()).createOrganizationPage(PAGE));
        assertThrows(UnsupportedOperationException.class, () -> new CompanyAdmin(PROFILE, HASH, true).createOrganizationPage(PAGE));
        assertThrows(UnsupportedOperationException.class, () -> new UniversityAdmin(PROFILE, HASH, true).createOrganizationPage(PAGE));
    }
    @Test void observerNotifiesTheStudentOfThePublishedOffer() {
        Student student = new Student(PROFILE, HASH, true, new AcademicInformation("S01", "2026", "CS"), new University());
        OfferObserver observer = student;
        var offer = mock(InternshipOffer.class);
        when(offer.getOfferId()).thenReturn(42L);
        var notifications = mock(INotificationManagement.class);

        observer.onOfferPublished(offer, notifications);

        verify(notifications).notifyUser(student.getUserId(), OfferEvent.OFFER_PUBLISHED, List.of(42L));
        verifyNoMoreInteractions(notifications);
    }
    @Test void unavailableInstitutionalDecisionsDoNotChangeAccounts() {
        var admin = new CompanyAdmin(PROFILE, HASH, true);
        var recruiter = new CompanyRecruiter(PROFILE, HASH, true, new Company());
        assertThrows(UnsupportedOperationException.class, () -> admin.verifyRecruiter(recruiter));
        assertEquals(AccountStatus.PENDING, recruiter.getAccountStatus());
        assertThrows(UnsupportedOperationException.class, recruiter::deleteAccount);
        assertThrows(UnsupportedOperationException.class, recruiter::viewNotifications);
    }
}
