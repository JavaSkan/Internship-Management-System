package Internship.Management.System.account;

import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.University;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import static org.junit.jupiter.api.Assertions.*;

class UserDomainTest {
    private static final ProfileData PROFILE = new ProfileData("Ada", "Lovelace", "ada@example.test", "123");
    private static final String HASH = PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("original-secret");
    private CompanyAdmin admin(boolean verified) { return new CompanyAdmin(PROFILE, HASH, verified); }

    @Test void emailVerificationDoesNotApproveInstitutionalMembership() {
        CompanyAdmin user = admin(false);
        assertEquals(AccountStatus.PENDING, user.getAccountStatus());
        assertFalse(user.isActive());
        user.markEmailVerified();
        assertTrue(user.getEmailVerified());
        assertEquals(AccountStatus.PENDING, user.getAccountStatus());
        assertFalse(user.isActive());
        user.setAccountStatus(AccountStatus.ACTIVE);
        assertTrue(user.isActive());
        user.setAccountStatus(AccountStatus.REJECTED);
        assertFalse(user.isActive());
        CompanyAdmin unverified = admin(false);
        unverified.setAccountStatus(AccountStatus.ACTIVE);
        assertFalse(unverified.isActive());
    }
    @Test void passwordOperationsHashRatherThanStoreSubmittedInput() {
        CompanyAdmin user = admin(true);
        assertTrue(user.verifyPassword("original-secret"));
        assertFalse(user.verifyPassword("wrong"));
        assertFalse(user.verifyPassword(null));
        user.changePassword("new-secret");
        assertNotEquals("new-secret", user.getPasswordHash());
        assertTrue(user.verifyPassword("new-secret"));
        assertFalse(user.verifyPassword("original-secret"));
        String hash = user.getPasswordHash();
        assertThrows(IllegalArgumentException.class, () -> user.changePassword(" "));
        assertEquals(hash, user.getPasswordHash());
        assertThrows(IllegalArgumentException.class, () -> new CompanyAdmin(PROFILE, "plaintext", true));
        assertThrows(IllegalArgumentException.class, () -> new CompanyAdmin(PROFILE, "{noop}plaintext", true));
    }
    @Test void profileChangesAreAtomicAndDoNotChangeIdentity() {
        CompanyAdmin user = admin(true);
        var id = user.getUserId();
        var created = user.getCreatedAt();
        assertThrows(IllegalArgumentException.class, () -> user.updateProfile(new ProfileData("Grace", " ", PROFILE.email(), "456")));
        assertEquals(PROFILE, user.getPersonalData());
        assertThrows(IllegalArgumentException.class, () -> user.updateProfile(new ProfileData("Grace", "Hopper", "other@example.test", "456")));
        assertEquals(PROFILE, user.getPersonalData());
        user.updateProfile(new ProfileData("Grace", "Hopper", PROFILE.email(), "456"));
        assertEquals("Grace", user.getFirstName());
        assertEquals(id, user.getUserId());
        assertEquals(created, user.getCreatedAt());
    }
    @Test void academicUpdateIsAtomicAndMembershipIsRequired() {
        var academic = new AcademicInformation("S01", "2026", "CS");
        Student user = new Student(PROFILE, HASH, true, academic, new University());
        assertThrows(IllegalArgumentException.class, () -> user.updateAcademicInformation(new AcademicInformation("S02", " ", "AI")));
        assertEquals("S01", user.getStudentNumber());
        assertThrows(NullPointerException.class, () -> new Student(PROFILE, HASH, true, academic, null));
        user.updateAcademicInformation(new AcademicInformation("S02", "2027", "AI"));
        assertEquals("S02", user.getStudentNumber());
        assertEquals(UserType.STUDENT, user.getAccountContext().userType());
        assertSame(user.getUniversity(), user.getAccountContext().organization());
    }
    @Test void rolesExposeTheirOwnContextWithoutGrantingAuthority() {
        var company = new Company();
        var recruiter = new CompanyRecruiter(PROFILE, HASH, true, company);
        var universityAdmin = new UniversityAdmin(PROFILE, HASH, true);
        assertEquals(UserType.COMPANY_RECRUITER, recruiter.getUserType());
        assertSame(company, recruiter.getAccountContext().organization());
        assertFalse(recruiter.isActive());
        assertEquals(UserType.COMPANY_ADMIN, admin(true).getUserType());
        assertEquals(UserType.UNIVERSITY_ADMIN, universityAdmin.getUserType());
        assertNull(universityAdmin.getAccountContext().organization());
        assertNull(universityAdmin.getSuccessionStatus());
        assertThrows(NullPointerException.class, () -> new CompanyRecruiter(PROFILE, HASH, true, null));
    }
    @Test void companyKeepsTheAdministratorContextInSyncWithItsOwningLink() {
        var company = new Company();
        var incumbent = admin(true);
        var successor = admin(true);
        company.assignAdministrator(incumbent);
        assertSame(company, incumbent.getCompany());
        assertTrue(company.isAdmin(incumbent.getUserId()));
        assertDoesNotThrow(incumbent::requirePersistenceMappings);
        assertThrows(IllegalArgumentException.class, () -> new Company().assignAdministrator(incumbent));
        assertThrows(IllegalStateException.class, () -> incumbent.synchronizeCompanyAssignment(null));

        company.assignAdministrator(successor);
        assertNull(incumbent.getCompany());
        assertSame(company, successor.getAccountContext().organization());
        assertTrue(company.isAdmin(successor.getUserId()));
    }

    @Test void missingOwningLinksCannotSilentlyLoseAdministratorContext() {
        assertThrows(IllegalStateException.class, () -> new CompanyAdmin(PROFILE, HASH, true, new Company()).requirePersistenceMappings());
        assertThrows(UnsupportedOperationException.class, () -> new UniversityAdmin(PROFILE, HASH, true, new University()).requirePersistenceMappings());
        assertDoesNotThrow(admin(true)::requirePersistenceMappings);
    }
}
