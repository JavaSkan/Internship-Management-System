package Internship.Management.System.account;

import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.Organization;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.util.List;

@Entity
@Table(name = "company_admins")
public class CompanyAdmin extends Administrator {
    // Company owns the incumbent link that also grants reassignment authority.
    @OneToOne(mappedBy = "administrator", fetch = FetchType.LAZY)
    private Company company;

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

    public void synchronizeCompanyAssignment(Company company) {
        if (company == null ? this.company != null && this.company.isAdmin(getUserId())
                : !company.isAdmin(getUserId())) {
            throw new IllegalStateException("Change the company administrator through Company.assignAdministrator");
        }
        this.company = company;
    }

    @Override protected void requirePersistenceMappings() {
        if (company != null && !company.isAdmin(getUserId())) {
            throw new IllegalStateException("The company must own the administrator assignment");
        }
    }
    @Override protected Company createOrganization(OrganizationPageData data) {
        Company organization = new Company(data.organizationData());
        organization.assignAdministrator(this);
        return organization;
    }
    public void verifyRecruiter(CompanyRecruiter recruiter) { throw unavailable("M1 institutional verification with M3 membership checks"); }
    public void rejectRecruiter(CompanyRecruiter recruiter) { throw unavailable("M1 institutional rejection with M3 membership checks"); }
    public List<CompanyRecruiter> viewRecruiters() { throw unavailable("M3 company membership retrieval"); }
    public void deleteRecruiterAccount(CompanyRecruiter recruiter) { throw unavailable("M1 authorized account cleanup"); }
    public void reassignOffers(List<InternshipOffer> offers, CompanyRecruiter targetHR) { throw unavailable("M4 atomic offer reassignment"); }
}
