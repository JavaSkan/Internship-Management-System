package Internship.Management.System.account;

import Internship.Management.System.application.Application;
import Internship.Management.System.application.ApplicationControl;
import Internship.Management.System.application.ApplicationRepository;
import Internship.Management.System.application.ApplicationView;
import Internship.Management.System.internship.Internship;
import Internship.Management.System.internship.InternshipControl;
import Internship.Management.System.internship.InternshipRepository;
import Internship.Management.System.internship.InternshipStatus;
import Internship.Management.System.internship.InternshipView;
import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.offer.OfferControl;
import Internship.Management.System.offer.OfferDetails;
import Internship.Management.System.offer.OfferRepository;
import Internship.Management.System.offer.OfferView;
import Internship.Management.System.organization.*;
import jakarta.persistence.*;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "company_recruiters")
public class CompanyRecruiter extends User {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    protected CompanyRecruiter() { }
    public CompanyRecruiter(ProfileData profile, String passwordHash, boolean emailVerified, Company company) {
        super(profile, passwordHash, emailVerified);
        this.company = Objects.requireNonNull(company, "Company is required");
    }
    @Override public UserType getUserType() { return UserType.COMPANY_RECRUITER; }
    public Company getCompany() { return company; }
    @Override protected Organization organizationContext() { return company; }
    public InternshipOffer createOffer() {
        throw unavailable("Offer publication requires OfferDetails supplied to OfferControl.publishOffer");
    }
    public void editOffer(InternshipOffer offer) {
        var request = AccountRequest.forUser(this);
        var details = new OfferDetails();
        details.setTitle(offer.getTitle());
        details.setDescription(offer.getDescription());
        details.setRequirements(offer.getRequirements());
        details.setLocation(offer.getLocation());
        details.setInternshipType(offer.getInternshipType());
        details.setStartDate(offer.getStartDate());
        details.setEndDate(offer.getEndDate());
        request.service(OfferControl.class).editOffer(request.principal(), offer.getOfferId(), details);
    }
    public void closeOffer(InternshipOffer offer) {
        var request = AccountRequest.forUser(this);
        request.service(OfferControl.class).closeOffer(request.principal(), offer.getOfferId());
    }
    public void reopenOffer(InternshipOffer offer) {
        var request = AccountRequest.forUser(this);
        request.service(OfferControl.class).reopenOffer(request.principal(), offer.getOfferId());
    }
    public List<Application> viewApplications(InternshipOffer offer) {
        var request = AccountRequest.forUser(this);
        request.service(OfferControl.class).getManagementDetails(request.principal(), offer.getOfferId());
        var applications = request.service(ApplicationControl.class);
        var ids = applications.getApplications(applications.authenticatedAccount(request.principal()), false)
                .applications().stream().map(ApplicationView.Summary::id).toList();
        return AccountRequest.records(request.service(ApplicationRepository.class), ids, Application::getApplicationId)
                .stream().filter(application -> offer.getOfferId().equals(application.getOfferId())).toList();
    }
    public void viewStudentProfile(Student student) {
        throw unavailable("Recruiter profile review requires an application ID and a response for the profile data");
    }
    public void acceptApplication(Application application) { decideApplication(application, ApplicationControl.Decision.ACCEPT, null); }
    public void rejectApplication(Application application, String reason) { decideApplication(application, ApplicationControl.Decision.REJECT, reason); }
    private void decideApplication(Application application, ApplicationControl.Decision decision, String reason) {
        var request = AccountRequest.forUser(this);
        var applications = request.service(ApplicationControl.class);
        applications.submitDecision(applications.authenticatedAccount(request.principal()), application.getApplicationId(), decision, reason);
    }
    public List<Internship> viewConfirmedInternships() {
        return viewAssignedInternships().stream().filter(internship -> internship.getStatus() == InternshipStatus.CONFIRMED).toList();
    }
    public void deleteOffer(InternshipOffer offer) {
        var request = AccountRequest.forUser(this);
        request.service(OfferControl.class).deleteOffer(request.principal(), offer.getOfferId(), true);
    }
    public void cancelInternship(Internship internship, String reason) {
        var request = AccountRequest.forUser(this);
        var internships = request.service(InternshipControl.class);
        internships.cancelInternship(internships.authenticatedAccount(request.principal()), internship.getInternshipId(), reason);
    }
    public void removeIntern(Internship internship, String reason) { cancelInternship(internship, reason); }
    public List<InternshipOffer> viewAssignedOffers() {
        var request = AccountRequest.forUser(this);
        var ids = request.service(OfferControl.class).getAssignedOffers(request.principal()).stream().map(OfferView::offerId).toList();
        return AccountRequest.records(request.service(OfferRepository.class), ids, InternshipOffer::getOfferId);
    }
    public List<Internship> viewAssignedInternships() {
        var request = AccountRequest.forUser(this);
        return request.internships();
    }
    public PromotionData getPromotionData() {
        return new PromotionData(getUserId(), getPersonalData(), getPasswordHash(), getCreatedAt(), getEmailVerified(), viewNotifications());
    }
}
