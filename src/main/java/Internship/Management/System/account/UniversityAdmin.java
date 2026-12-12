package Internship.Management.System.account;

import Internship.Management.System.application.Application;
import Internship.Management.System.document.Document;
import Internship.Management.System.internship.Internship;
import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.organization.*;
import jakarta.persistence.*;
import java.util.List;
import Internship.Management.System.organization.succession.SuccessionStatus;

@Entity
@Table(name = "university_admins")
public class UniversityAdmin extends Administrator {
    @Enumerated(EnumType.STRING)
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
    public List<Student> viewStudents() { throw unavailable("M3 university membership retrieval"); }
    public List<Application> viewPendingApplications() { throw unavailable("M2 university review retrieval"); }
    public void approveApplication(Application application) { throw unavailable("M2 university approval"); }
    public void rejectApplication(Application application, String reason) { throw unavailable("M2 university rejection"); }
    public List<Internship> viewApprovedInternships() { throw unavailable("M5 university internship retrieval"); }
    public void verifyStudent(Student student) { throw unavailable("M1 institutional verification with M3 membership checks"); }
    public void rejectStudent(Student student) { throw unavailable("M1 institutional rejection with M3 membership checks"); }
    public void repostOffer(InternshipOffer offer) { throw unavailable("M5 university reposting"); }
    public void removeRepost(InternshipOffer offer) { throw unavailable("M5 repost removal"); }
    public void deleteStudentAccount(Student student) { throw unavailable("M1 authorized student cleanup"); }
    public void selectSuccessor(UniversityAdmin candidate) { throw unavailable("M1 atomic university succession"); }
    public void rejectSuccessor(UniversityAdmin candidate) { throw unavailable("M1 succession rejection"); }
    public void requestSuccession(University university) { throw unavailable("M1 pending SuccessionRequest registration"); }
    public void rejectSuccessorRequest() { throw unavailable("M1 succession decision"); }
}
