package Internship.Management.System.account;

import Internship.Management.System.application.Application;
import Internship.Management.System.document.Document;
import Internship.Management.System.internship.Internship;
import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.organization.*;
import jakarta.persistence.*;
import java.util.List;
import java.util.ArrayList;
import java.util.Objects;

@Entity
@Table(name = "company_recruiters")
public class CompanyRecruiter extends User {
    // Exactly one company; 0..* assigned offers. M3/M4 entity mappings are pending.
    @Transient private Company company;
    @Transient private List<InternshipOffer> assignedOffers = new ArrayList<>();

    protected CompanyRecruiter() { }
    public CompanyRecruiter(ProfileData profile, String passwordHash, boolean emailVerified, Company company) {
        super(profile, passwordHash, emailVerified);
        this.company = Objects.requireNonNull(company, "Company is required");
    }
    @Override public UserType getUserType() { return UserType.COMPANY_RECRUITER; }
    public Company getCompany() { return company; }
    @Override protected Organization organizationContext() { return company; }
    @Override protected void requirePersistenceMappings() {
        throw unavailable("M3 company entity mapping required to persist recruiter membership");
    }
    public InternshipOffer createOffer() { throw unavailable("M4 offer publication"); }
    public void editOffer(InternshipOffer offer) { throw unavailable("M4 offer editing"); }
    public void closeOffer(InternshipOffer offer) { throw unavailable("M4 offer closure"); }
    public void reopenOffer(InternshipOffer offer) { throw unavailable("M4 offer reopening"); }
    public List<Application> viewApplications(InternshipOffer offer) { throw unavailable("M2 authorized application retrieval"); }
    public void viewStudentProfile(Student student) { throw unavailable("M5 authorized profile access"); }
    public void acceptApplication(Application application) { throw unavailable("M2 recruiter acceptance"); }
    public void rejectApplication(Application application, String reason) { throw unavailable("M2 recruiter rejection"); }
    public List<Internship> viewConfirmedInternships() { throw unavailable("M5 internship retrieval"); }
    public void deleteOffer(InternshipOffer offer) { throw unavailable("M4 offer removal"); }
    public void cancelInternship(Internship internship, String reason) { throw unavailable("M5 internship cancellation"); }
    public void removeIntern(Internship internship, String reason) { throw unavailable("M5 intern removal"); }
    public List<InternshipOffer> viewAssignedOffers() { throw unavailable("M4 assigned offer retrieval"); }
    public List<Internship> viewAssignedInternships() { throw unavailable("M5 assigned internship retrieval"); }
    public PromotionData getPromotionData() { throw unavailable("M1 succession snapshot including M5 notifications"); }
}
