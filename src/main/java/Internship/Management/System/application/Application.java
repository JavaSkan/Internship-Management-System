package Internship.Management.System.application;

import Internship.Management.System.application.state.ApplicationState;
import Internship.Management.System.application.state.ApplicationState.Event;
import Internship.Management.System.document.DocumentType;
import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "applications", indexes = {
        @Index(name = "applications_student_offer_idx", columnList = "student_id,offer_id"),
        @Index(name = "applications_university_status_idx", columnList = "university_at_submission_id,status"),
        @Index(name = "applications_offer_idx", columnList = "offer_id")
})
public class Application {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "application_id")
    private Long applicationId;

    @Version
    @Column(name = "version")
    private long version;

    // External records are referenced by their shared IDs until the owners' mappings are available.
    @Column(name = "student_id")
    private UUID studentId;
    @Column(name = "offer_id", nullable = false, updatable = false)
    private Long offerId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "offer_id", insertable = false, updatable = false)
    private Internship.Management.System.offer.InternshipOffer offer;
    @Column(name = "university_at_submission_id")
    private Long universityAtSubmissionId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "university_at_submission_id", insertable = false, updatable = false)
    private Internship.Management.System.organization.University universityAtSubmission;
    @OneToOne(mappedBy = "application", fetch = FetchType.LAZY)
    private Internship.Management.System.internship.Internship internship;

    @Column(nullable = false, updatable = false)
    private LocalDateTime submittedAt;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApplicationStatus status;
    @Column(name = "recruiter_decision_at")
    private LocalDateTime recruiterDecisionAt;
    @Column(name = "student_confirmed_at")
    private LocalDateTime studentConfirmedAt;
    @Column(name = "university_decision_at")
    private LocalDateTime universityDecisionAt;
    @Column(name = "accepted_by")
    private UUID acceptedBy;
    @Column(name = "reserved_start_date")
    private LocalDate reservedStartDate;
    @Column(name = "reserved_end_date")
    private LocalDate reservedEndDate;

    @Column(columnDefinition = "text")
    private String motivation;
    @Column(columnDefinition = "text")
    private String rejectionReason;

    @ElementCollection
    @CollectionTable(name = "application_submitted_documents", joinColumns = @JoinColumn(name = "application_id"))
    @MapKeyColumn(name = "document_id")
    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false)
    private Map<Long, DocumentType> submittedDocuments = new LinkedHashMap<>();

    protected Application() { }

    static Application submit(UUID student, long offer, long university, String motivation, LocalDateTime now) {
        Application application = new Application();
        application.studentId = Objects.requireNonNull(student);
        application.offerId = offer;
        application.universityAtSubmissionId = university;
        application.submittedAt = Objects.requireNonNull(now);
        application.status = ApplicationStatus.PENDING;
        application.motivation = optionalText(motivation);
        return application;
    }

    void attachSubmittedDocuments(Map<Long, DocumentType> documents) {
        if (!submittedDocuments.isEmpty() || status != ApplicationStatus.PENDING
                || count(documents, DocumentType.CV) != 1 || count(documents, DocumentType.COVER_LETTER) != 1) {
            throw new IllegalStateException("A new application must have one CV and one cover letter.");
        }
        submittedDocuments.putAll(documents);
    }

    private static long count(Map<Long, DocumentType> documents, DocumentType type) {
        return documents.values().stream().filter(type::equals).count();
    }

    void accept(UUID recruiter, LocalDateTime now) {
        transition(Event.ACCEPT, null);
        acceptedBy = Objects.requireNonNull(recruiter);
        recruiterDecisionAt = now;
    }

    void reject(String reason, LocalDateTime now) {
        transition(Event.REJECT, reason);
        recruiterDecisionAt = now;
    }

    void confirmByStudent(LocalDate start, LocalDate end, LocalDateTime now) {
        if (start == null || end == null || !start.isBefore(end)) {
            throw new ApplicationException(ApplicationException.Kind.CONFLICT, "The offer dates are unavailable or invalid.");
        }
        transition(Event.CONFIRM, null);
        reservedStartDate = start;
        reservedEndDate = end;
        studentConfirmedAt = now;
    }

    void approveByUniversity(LocalDateTime now) {
        transition(Event.APPROVE, null);
        universityDecisionAt = now;
        releaseDates();
    }

    void rejectByUniversity(String reason, LocalDateTime now) {
        transition(Event.UNIVERSITY_REJECT, reason);
        universityDecisionAt = now;
        releaseDates();
    }

    void withdraw() {
        transition(Event.WITHDRAW, null);
        releaseDates();
    }

    void cancelOnArchive() {
        transition(Event.ARCHIVE, null);
        releaseDates();
    }

    private void transition(Event event, String reason) {
        status = ApplicationState.forStatus(status).handle(event, reason);
        if (event == Event.REJECT || event == Event.UNIVERSITY_REJECT) rejectionReason = optionalText(reason);
    }

    private void releaseDates() {
        reservedStartDate = null;
        reservedEndDate = null;
    }

    void eraseStudent() {
        if (status.isUnresolved()) withdraw();
        studentId = null;
        motivation = null;
        rejectionReason = null;
        submittedDocuments.clear();
    }

    void detachUniversity() {
        universityAtSubmissionId = null;
    }

    void detachRecruiter() {
        acceptedBy = null;
        rejectionReason = null;
    }

    private static String optionalText(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    public Long getApplicationId() { return applicationId; }
    public UUID getStudentId() { return studentId; }
    public Long getOfferId() { return offerId; }
    public Long getUniversityAtSubmissionId() { return universityAtSubmissionId; }
    public Internship.Management.System.internship.Internship getInternship() { return internship; }
    public ApplicationStatus getStatus() { return status; }
    public boolean isFullyApproved() { return status == ApplicationStatus.APPROVED; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public LocalDateTime getRecruiterDecisionAt() { return recruiterDecisionAt; }
    public LocalDateTime getStudentConfirmedAt() { return studentConfirmedAt; }
    public LocalDateTime getUniversityDecisionAt() { return universityDecisionAt; }
    public UUID getAcceptedBy() { return acceptedBy; }
    public String getMotivation() { return motivation; }
    public String getRejectionReason() { return rejectionReason; }
    public LocalDate getReservedStartDate() { return reservedStartDate; }
    public LocalDate getReservedEndDate() { return reservedEndDate; }
    public Map<Long, DocumentType> getSubmittedDocuments() { return Map.copyOf(submittedDocuments); }
}
