package Internship.Management.System.organization;

import Internship.Management.System.account.Administrator;
import Internship.Management.System.account.UniversityAdmin;
import Internship.Management.System.account.Student;
import Internship.Management.System.application.Application;
import Internship.Management.System.application.ApplicationStatus;
import Internship.Management.System.internship.Internship;
import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.organization.succession.SuccessionRequest;
import Internship.Management.System.organization.succession.SuccessionStatus;

import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Objects;

@Entity
@Table(name="university")
public class University implements Organization {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "university_id")
    private Long universityId;


    @Column(name = "name")
    private String name;
    @Column(name = "description")
    private String description;
    @Column(name = "address")
    private String address;
    @Column(name = "email")
    private String email;
    @Column(name = "phone_number")
    private String phoneNumber;
    @Column(name = "website")
    private String website;

    @OneToOne(optional = false)
    @JoinColumn(name = "administrator_id", nullable = false, unique = true)
    private UniversityAdmin administrator;

    @OneToMany(mappedBy = "university")
    private List<Student> students = new ArrayList<>();

    @OneToMany(mappedBy = "universityAtSubmission")
    private List<Application> applications = new ArrayList<>();

    @OneToMany(mappedBy = "university")
    private List<SuccessionRequest> successionRequests = new ArrayList<>();

    @ManyToMany
    @JoinTable(
            name = "university_reposts",
            joinColumns = @JoinColumn(name = "university_id"),
            inverseJoinColumns = @JoinColumn(name = "offer_id"))
    private Set<InternshipOffer> repostedOffers = new HashSet<>();

    protected University() {
    }

    public University(OrganizationPageData data) {
        updateDetails(data);
    }

    @Override
    public void updateDetails(OrganizationPageData changes) {
        this.name = changes.name();
        this.description = changes.description();
        this.address = changes.address();
        this.email = changes.email();
        this.phoneNumber = changes.phoneNumber();
        this.website = changes.website();
    }

    public Long getUniversityId() {
        return universityId;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public OrganizationPageData getPageData() {
        return new OrganizationPageData(
                name, description, address,
                email, phoneNumber, website, null);
    }

    @Override
    public UniversityAdmin getAdministrator() {
        return administrator;
    }

    @Override
    public void assignAdministrator(Administrator administrator) {
        if (!(administrator instanceof UniversityAdmin universityAdmin)) {
            throw new IllegalArgumentException(
                    "University administrator required.");
        }

        UniversityAdmin previous = this.administrator;
        this.administrator = universityAdmin;
        if (previous != null && previous != universityAdmin) previous.synchronizeUniversityAssignment(null);
        universityAdmin.synchronizeUniversityAssignment(this);
    }

    public List<Student> getStudents() {
        return List.copyOf(students);
    }

    public List<Application> getPendingApplications() {
        return applications.stream()
                .filter(application ->
                        application.getStatus() ==
                                ApplicationStatus.STUDENT_CONFIRMED)
                .toList();
    }

    public List<Internship> getApprovedInternships() {
        return applications.stream()
                .filter(application ->
                        application.getStatus() ==
                                ApplicationStatus.APPROVED)
                .map(Application::getInternship)
                .filter(Objects::nonNull)
                .toList();
    }

    public List<UniversityAdmin> getPendingCandidates() {
        return successionRequests.stream()
                .filter(request ->
                        request.getStatus() == SuccessionStatus.PENDING)
                .map(SuccessionRequest::getCandidate)
                .toList();
    }

    public List<UniversityAdmin> getUnassignedCandidates() {
        return successionRequests.stream().map(SuccessionRequest::getCandidate)
                .filter(candidate -> candidate.getUniversity() == null).distinct().toList();
    }

    public void addOfferLink(InternshipOffer offer) {
        repostedOffers.add(offer);
    }

    public void removeOfferLink(InternshipOffer offer) {
        repostedOffers.remove(offer);
    }
}
