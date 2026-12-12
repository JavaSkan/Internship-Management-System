package Internship.Management.System.application;

import Internship.Management.System.account.UserType;
import Internship.Management.System.document.DocumentType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class ApplicationView {
    private ApplicationView() { }

    public record Summary(long id, String offerTitle, String companyName, String studentName,
                          ApplicationStatus status, LocalDateTime submittedAt) { }
    public record Document(long id, String fileName, DocumentType type) { }
    public record Details(Summary application, String motivation, String decisionReason,
                          LocalDate reservedStartDate, LocalDate reservedEndDate, LocalDateTime recruiterDecisionAt,
                          LocalDateTime studentConfirmedAt, LocalDateTime universityDecisionAt,
                          List<Document> submittedDocuments, ApplicationPorts.StudentProfile studentProfile,
                          boolean canReview, boolean canConfirm,
                          boolean canWithdraw, String reviewStage) { }
    public record Page(UserType userType, List<Summary> applications) { }
    public record Offer(long id, String title, String companyName, LocalDate startDate, LocalDate endDate) { }
    public record Form(Offer offer, List<Document> cvs, List<Document> coverLetters, List<Document> documents,
                       Long currentCvId) { }
}
