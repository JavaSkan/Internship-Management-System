package Internship.Management.System.account;

import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.Organization;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.util.List;

@Entity
@Table(name = "company_admins")
public class CompanyAdmin extends Administrator {
    // UML: 0..1 company per administrator; each established company has one incumbent.
    @Transient private Company company;

    protected CompanyAdmin() { }
    public CompanyAdmin(ProfileData profile, String passwordHash, boolean emailVerified) {
        this(profile, passwordHash, emailVerified, null);
    }
    public CompanyAdmin(ProfileData profile, String passwordHash, boolean emailVerified, Company company) {
        super(profile, passwordHash, emailVerified);
        this.company = company;
    }
    @Override public UserType getUserType() { return UserType.COMPANY_ADMIN; }
    public Company getCompany() { return company; }
    @Override protected Organization organizationContext() { return company; }
    @Override protected void requirePersistenceMappings() {
        if (company != null) throw unavailable("M3 company entity mapping required to persist administrator assignment");
    }
    @Override protected Company createOrganization(OrganizationPageData data) {
        throw unavailable("M3 Company product creation, administrator assignment and persistence");
    }
    public void verifyRecruiter(CompanyRecruiter recruiter) { throw unavailable("M1 institutional verification with M3 membership checks"); }
    public void rejectRecruiter(CompanyRecruiter recruiter) { throw unavailable("M1 institutional rejection with M3 membership checks"); }
    public List<CompanyRecruiter> viewRecruiters() { throw unavailable("M3 company membership retrieval"); }
    public void deleteRecruiterAccount(CompanyRecruiter recruiter) { throw unavailable("M1 authorized account cleanup"); }
    public void reassignOffers(List<InternshipOffer> offers, CompanyRecruiter targetHR) { throw unavailable("M4 atomic offer reassignment"); }
}
