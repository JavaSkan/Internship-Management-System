package Internship.Management.System.account;

import Internship.Management.System.offer.*;
import Internship.Management.System.organization.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import java.lang.reflect.Modifier;
import static org.junit.jupiter.api.Assertions.*;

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
    @Test void observerParticipantUsesTheSharedInterfaceAndFailsExplicitlyUntilM5IsAvailable() {
        Student student = new Student(PROFILE, HASH, true, new AcademicInformation("S01", "2026", "CS"), new University());
        OfferObserver observer = student;
        assertThrows(UnsupportedOperationException.class, () -> observer.onOfferPublished(new InternshipOffer()));
    }
    @Test void unassignedAdministratorCannotDecideInstitutionalVerification() {
        var admin = new CompanyAdmin(PROFILE, HASH, true);
        admin.setAccountStatus(AccountStatus.ACTIVE);
        var recruiter = new CompanyRecruiter(PROFILE, HASH, true, new Company());
        assertThrows(IllegalStateException.class, () -> admin.verifyRecruiter(recruiter));
        assertEquals(AccountStatus.PENDING, recruiter.getAccountStatus());
    }

    @Test void unavailableAccountOperationsStillFailExplicitly() {
        var recruiter = new CompanyRecruiter(PROFILE, HASH, true, new Company());
        assertThrows(UnsupportedOperationException.class, recruiter::deleteAccount);
        assertThrows(UnsupportedOperationException.class, recruiter::viewNotifications);
    }
}
