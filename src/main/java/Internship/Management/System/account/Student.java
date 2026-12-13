package Internship.Management.System.account;

import Internship.Management.System.application.Application;
import Internship.Management.System.application.ApplicationControl;
import Internship.Management.System.application.ApplicationRepository;
import Internship.Management.System.application.ApplicationView;
import Internship.Management.System.application.submission.SubmissionRequest;
import Internship.Management.System.application.submission.SubmissionRequest.FileSelection;
import Internship.Management.System.account.access.AccessLevel;
import Internship.Management.System.account.access.LoginControl;
import Internship.Management.System.document.Document;
import Internship.Management.System.document.DocumentControl;
import Internship.Management.System.internship.Internship;
import Internship.Management.System.internship.InternshipType;
import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.offer.OfferControl;
import Internship.Management.System.offer.OfferFilters;
import Internship.Management.System.offer.OfferRepository;
import Internship.Management.System.offer.OfferView;
import Internship.Management.System.organization.*;
import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.notification.NotificationEvent;
import jakarta.persistence.*;
import java.util.List;
import Internship.Management.System.document.DocumentType;
import Internship.Management.System.offer.OfferObserver;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.access.AccessDeniedException;
import java.io.IOException;
import java.io.UncheckedIOException;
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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_cv_id")
    private Document currentCV;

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
    public Document uploadProfileDocument(MultipartFile file, DocumentType type) {
        try {
            return activeRequest().service(DocumentControl.class).uploadProfileDocument(this, file, type);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
    public List<Document> getMyDocuments() {
        return activeRequest().service(DocumentControl.class).getMyDocuments(this);
    }
    public void deleteDocument(Document document) {
        activeRequest().service(DocumentControl.class).deleteDocument(this, document.getDocumentId());
    }
    public void setCurrentCV(Document document) {
        if (document != null && (!document.isCV() || document.getProfileOwner() == null
                || !getUserId().equals(document.getProfileOwner().getUserId()))) {
            throw new IllegalArgumentException("Select one of your own CVs.");
        }
        currentCV = document;
    }
    public Document getCV() { return currentCV; }
    public List<InternshipOffer> browseOffers() { return searchOffers(null, Map.of()); }
    public List<InternshipOffer> searchOffers(String keyword, Map<String, String> filters) {
        var request = AccountRequest.forUser(this);
        String type = filters == null ? null : filters.get("internshipType");
        String location = filters == null ? null : filters.get("location");
        var criteria = new OfferFilters(type == null || type.isBlank() ? null : InternshipType.valueOf(type.strip()), location);
        var ids = request.service(OfferControl.class).searchOpenOffers(request.principal(), keyword, criteria)
                .stream().map(OfferView::offerId).toList();
        return AccountRequest.records(request.service(OfferRepository.class), ids, InternshipOffer::getOfferId);
    }
    public Application apply(InternshipOffer offer, Document cv, Document coverLetter,
                             List<Document> additionalFiles, String motivation) {
        var request = activeRequest();
        var control = request.service(ApplicationControl.class);
        var submission = new SubmissionRequest(control.authenticatedAccount(request.principal()), offer.getOfferId(),
                selection(cv), selection(coverLetter),
                additionalFiles == null ? List.of() : additionalFiles.stream().map(Student::selection).toList(), motivation);
        return request.service(ApplicationRepository.class).findById(control.submitApplication(submission)).orElseThrow();
    }
    private static FileSelection selection(Document document) {
        if (document == null) return null;
        return new FileSelection(Objects.requireNonNull(document.getDocumentId(), "A saved document is required"), null);
    }
    public void confirmApplication(Application application) {
        var request = activeRequest();
        var control = request.service(ApplicationControl.class);
        control.confirmApplication(control.authenticatedAccount(request.principal()), application.getApplicationId());
    }
    public void withdrawApplication(Application application) {
        var request = activeRequest();
        var control = request.service(ApplicationControl.class);
        control.withdrawApplication(control.authenticatedAccount(request.principal()), application.getApplicationId());
    }
    public List<Application> viewApplications() {
        var request = activeRequest();
        var control = request.service(ApplicationControl.class);
        var ids = control.getApplications(control.authenticatedAccount(request.principal()), false)
                .applications().stream().map(ApplicationView.Summary::id).toList();
        return AccountRequest.records(request.service(ApplicationRepository.class), ids, Application::getApplicationId);
    }
    public List<Internship> viewInternships() { return activeRequest().internships(); }
    public void follow(Company company) { company.addFollower(this); }
    public void unfollow(Company company) { company.removeFollower(this); }
    public Document viewDocument(Long documentId) {
        return activeRequest().service(DocumentControl.class).requireOwnedDocument(this, documentId);
    }

    private AccountRequest activeRequest() {
        var request = AccountRequest.forUser(this);
        if (request.service(LoginControl.class).accessFor(request.principal()) != AccessLevel.FULL_ROLE_ACCESS) {
            throw new AccessDeniedException("Active student access is required");
        }
        return request;
    }
    @Override
    public void onOfferPublished(InternshipOffer offer, INotificationManagement notifications) {
        if (getEmailVerified() && getAccountStatus() != AccountStatus.REJECTED) {
            notifications.notifyUser(this, NotificationEvent.OFFER_PUBLISHED, offer.getOfferId());
        }
    }
}
