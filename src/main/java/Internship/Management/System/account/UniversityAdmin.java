package Internship.Management.System.account;

import Internship.Management.System.application.Application;
import Internship.Management.System.application.ApplicationControl;
import Internship.Management.System.account.registration.VerificationControl;
import Internship.Management.System.internship.Internship;
import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.organization.*;
import jakarta.persistence.*;
import java.util.List;
import Internship.Management.System.organization.succession.SuccessionStatus;
import Internship.Management.System.organization.succession.AdministrationTransferControl;
import Internship.Management.System.organization.succession.SuccessionRequestRepository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Entity
@Table(name = "university_admins")
public class UniversityAdmin extends Administrator {
    @Enumerated(EnumType.STRING)
    @Column(name = "succession_status")
    private SuccessionStatus successionStatus;
    // Incumbent association only (0..1). Pending candidates use SuccessionRequest,
    // not this current-administrator relationship; M1 succession workflow is pending.
    @OneToOne(mappedBy = "administrator", fetch = FetchType.LAZY)
    private University university;

    protected UniversityAdmin() { }
    public UniversityAdmin(ProfileData profile, String passwordHash, boolean emailVerified) {
        this(profile, passwordHash, emailVerified, null);
    }
    public UniversityAdmin(ProfileData profile, String passwordHash, boolean emailVerified, University university) {
        super(profile, passwordHash, emailVerified);
        this.university = university;
    }
    @Override public UserType getUserType() { return UserType.UNIVERSITY_ADMIN; }
    public University getUniversity() { return university; }
    public SuccessionStatus getSuccessionStatus() { return successionStatus; }
    void initializeSuccessionCandidate() {
        if (university != null || successionStatus != null) {
            throw new IllegalStateException("Only an unassigned administrator can become a pending candidate");
        }
        successionStatus = SuccessionStatus.PENDING;
    }
    @Override protected Organization organizationContext() { return university; }
    @Override protected SuccessionStatus successionContext() { return successionStatus; }
    public void synchronizeUniversityAssignment(University university) { this.university = university; }
    public void decideSuccession(SuccessionStatus decision) {
        if (successionStatus != SuccessionStatus.PENDING || decision == SuccessionStatus.PENDING || decision == null) {
            throw new IllegalStateException("Only a pending succession candidate can be decided.");
        }
        successionStatus = decision;
        setAccountStatus(decision == SuccessionStatus.ACCEPTED ? AccountStatus.ACTIVE : AccountStatus.REJECTED);
    }
    @Override protected University createOrganization(OrganizationPageData data) {
        University organization = new University(data.organizationData());
        organization.assignAdministrator(this);
        return organization;
    }
    public List<Student> viewStudents() { return readOwnOrganization(organization -> ((University) organization).getStudents()); }
    public List<Application> viewPendingApplications() {
        return readOwnOrganization(organization -> ((University) organization).getPendingApplications());
    }
    public void approveApplication(Application application) { decideApplication(application, ApplicationControl.Decision.APPROVE, null); }
    public void rejectApplication(Application application, String reason) { decideApplication(application, ApplicationControl.Decision.REJECT, reason); }
    private void decideApplication(Application application, ApplicationControl.Decision decision, String reason) {
        var request = AccountRequest.forUser(this);
        var applications = request.service(ApplicationControl.class);
        applications.submitDecision(applications.authenticatedAccount(request.principal()), application.getApplicationId(), decision, reason);
    }
    public List<Internship> viewApprovedInternships() {
        return readOwnOrganization(organization -> ((University) organization).getApprovedInternships());
    }
    public void verifyStudent(Student student) { decideStudent(student, AccountStatus.ACTIVE); }
    public void rejectStudent(Student student) { decideStudent(student, AccountStatus.REJECTED); }
    private void decideStudent(Student student, AccountStatus status) {
        var request = AccountRequest.forUser(this);
        request.service(InstitutionalVerificationControl.class).submitDecision(request.principal(), student.getUserId(), status);
    }
    public void repostOffer(InternshipOffer offer) {
        var request = AccountRequest.forUser(this);
        var pages = request.service(PageControl.class);
        pages.repost(request.principal(), pages.getOwnRepostPage(request.principal()).universityId(), offer.getOfferId());
    }
    public void removeRepost(InternshipOffer offer) {
        var request = AccountRequest.forUser(this);
        var pages = request.service(PageControl.class);
        pages.removeRepost(request.principal(), pages.getOwnRepostPage(request.principal()).universityId(), offer.getOfferId());
    }
    public void deleteStudentAccount(Student student) {
        var request = AccountRequest.forUser(this);
        request.service(AccountControl.class).requestDeletion(request.principal(), student.getUserId());
    }
    public void selectSuccessor(UniversityAdmin candidate) { transferAdministration(candidate); }
    public void rejectSuccessor(UniversityAdmin candidate) {
        var request = AccountRequest.forUser(this);
        request.service(AdministrationTransferControl.class).submitAction(request.principal(), candidate.getUserId(),
                AdministrationTransferControl.Action.REJECT);
    }
    public void requestSuccession(University university) {
        var request = AccountRequest.forUser(this);
        if (university == null || university.getUniversityId() == null) {
            throw new IllegalArgumentException("An existing university is required");
        }
        new TransactionTemplate(request.service(PlatformTransactionManager.class)).executeWithoutResult(transaction -> {
            var users = request.service(UserRepository.class);
            var candidate = users.lockUser(getUserId()).flatMap(users::findById)
                    .filter(UniversityAdmin.class::isInstance).map(UniversityAdmin.class::cast).orElseThrow();
            var registration = candidate.getRegistrationContext();
            if (!candidate.getEmailVerified() || candidate.getUniversity() != null || registration == null
                    || !university.getUniversityId().equals(registration.organizationId())
                    || (candidate.getSuccessionStatus() != SuccessionStatus.PENDING
                        && candidate.getSuccessionStatus() != SuccessionStatus.REJECTED)) {
                throw new IllegalStateException("A verified succession candidate for this university is required");
            }
            var requests = request.service(SuccessionRequestRepository.class);
            if (requests.existsByCandidateUserIdAndUniversityIdAndStatus(getUserId(), university.getUniversityId(),
                    SuccessionStatus.PENDING)) {
                throw new IllegalStateException("A succession request is already pending");
            }
            candidate.successionStatus = SuccessionStatus.PENDING;
            candidate.setAccountStatus(AccountStatus.PENDING);
            request.service(VerificationControl.class).submitSuccessionRequest(candidate);
        });
    }
    public void rejectSuccessorRequest() {
        var request = AccountRequest.current();
        request.service(AdministrationTransferControl.class).submitAction(request.principal(), getUserId(),
                AdministrationTransferControl.Action.REJECT);
    }
}
