package Internship.Management.System.account;

import Internship.Management.System.application.Application;
import Internship.Management.System.document.Document;
import Internship.Management.System.internship.Internship;
import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.organization.*;
import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.notification.INotificationManagement.OfferEvent;
import jakarta.persistence.*;
import java.util.List;
import Internship.Management.System.document.DocumentType;
import Internship.Management.System.offer.OfferObserver;
import org.springframework.web.multipart.MultipartFile;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;

@Entity
@Table(name = "students")
public class Student extends User implements OfferObserver {
    @Column(nullable = false)
    private String studentNumber;
    @Column(nullable = false)
    private String academicYear;
    @Column(nullable = false)
    private String specialization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "university_id", nullable = false)
    private University university;

    // Other modules own document, application and follow data.
    @Transient private List<Document> profileDocuments = new ArrayList<>();
    @Transient private Document currentCV;
    @Transient private List<Application> applications = new ArrayList<>();
    @Transient private List<Company> followedCompanies = new ArrayList<>();

    protected Student() { }
    public Student(ProfileData profile, String passwordHash, boolean emailVerified,
                   AcademicInformation academic, University university) {
        super(profile, passwordHash, emailVerified);
        this.university = Objects.requireNonNull(university, "University is required");
        updateAcademicInformation(academic);
    }
    @Override public UserType getUserType() { return UserType.STUDENT; }
    public String getStudentNumber() { return studentNumber; }
    public String getAcademicYear() { return academicYear; }
    public String getSpecialization() { return specialization; }
    public University getUniversity() { return university; }
    @Override protected Organization organizationContext() { return university; }
    public void updateAcademicInformation(AcademicInformation data) {
        Objects.requireNonNull(data, "Academic information is required");
        String number = requireText(data.studentNumber(), "Student number");
        String year = requireText(data.academicYear(), "Academic year");
        String subject = requireText(data.specialization(), "Specialization");
        studentNumber = number;
        academicYear = year;
        specialization = subject;
    }
    public Document uploadProfileDocument(MultipartFile file, DocumentType type) { throw unavailable("M3 document upload"); }
    public List<Document> getMyDocuments() { throw unavailable("M3 document retrieval"); }
    public void deleteDocument(Document document) { throw unavailable("M3 document deletion"); }
    public void setCurrentCV(Document document) { throw unavailable("M3 owned profile-CV validation"); }
    public Document getCV() { throw unavailable("M3 current-CV retrieval"); }
    public List<InternshipOffer> browseOffers() { throw unavailable("M4 open-offer retrieval"); }
    public List<InternshipOffer> searchOffers(String keyword, Map<String, String> filters) { throw unavailable("M4 offer search"); }
    public Application apply(InternshipOffer offer, Document cv, Document coverLetter,
                             List<Document> additionalFiles, String motivation) { throw unavailable("M2 application submission"); }
    public void confirmApplication(Application application) { throw unavailable("M2 student confirmation"); }
    public void withdrawApplication(Application application) { throw unavailable("M2 application withdrawal"); }
    public List<Application> viewApplications() { throw unavailable("M2 application retrieval"); }
    public List<Internship> viewInternships() { throw unavailable("M5 internship retrieval"); }
    public void follow(Company company) { throw unavailable("M5 company following"); }
    public void unfollow(Company company) { throw unavailable("M5 company unfollowing"); }
    public Document viewDocument(Long documentId) { throw unavailable("M3 authorized document access"); }
    @Override
    public void onOfferPublished(InternshipOffer offer, INotificationManagement notifications) {
        notifications.notifyUser(getUserId(), OfferEvent.OFFER_PUBLISHED, List.of(offer.getOfferId()));
    }
}
