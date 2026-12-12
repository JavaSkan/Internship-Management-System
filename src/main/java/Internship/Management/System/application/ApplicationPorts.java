package Internship.Management.System.application;

import Internship.Management.System.account.UserType;
import Internship.Management.System.document.DocumentType;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Consumer contracts for records owned by M1, M3, M4 and M5. No adapter fabricates live data. */
public final class ApplicationPorts {
    private ApplicationPorts() { }

    public record Account(UUID id, UserType type, boolean active, Long universityId, String displayName) { }
    public record StudentProfile(String academicYear, String specialization) { }

    public interface Accounts {
        /** Resolves the name supplied by the authenticated servlet principal. */
        Optional<Account> authenticatedAccount(String principalName);
        Optional<Account> find(UUID id);
        Optional<StudentProfile> studentProfile(UUID studentId);
        /** Returns the current active incumbent, excluding succession candidates. */
        Optional<UUID> universityAdministrator(long universityId);
        default boolean isCurrentUniversityAdministrator(long universityId, UUID accountId) {
            return universityAdministrator(universityId).filter(accountId::equals).isPresent();
        }
        /** Protects the incumbent assignment until the current decision transaction completes. */
        boolean lockUniversityAdministrator(long universityId, UUID accountId);
    }

    public record Offer(long id, boolean open, UUID recruiterId, String title, String companyName,
                        LocalDate startDate, LocalDate endDate) { }

    public interface Offers {
        Optional<Offer> find(long id);
        /** Reads and locks the offer against status, assignment and date changes until commit. */
        Optional<Offer> findForUpdate(long id);
        List<Long> assignedOfferIds(UUID recruiterId);
    }

    public record Document(long id, UUID ownerId, DocumentType type, String fileName,
                           boolean profileFile, boolean pdf, long size) { }
    public record Pdf(String fileName, Resource content) { }

    public interface Documents {
        List<Document> profileDocuments(UUID studentId);
        Optional<Long> currentCvId(UUID studentId);
        /** Locks the saved version against removal or replacement until commit. */
        Optional<Document> findForSubmission(long documentId);
        /** Validates PDF content without saving or publishing the upload. */
        boolean validUpload(MultipartFile upload);
        /** Store a private file for this application. Compensate storage if the caller rolls back. */
        long storeForApplication(long applicationId, UUID studentId, DocumentType type, MultipartFile upload);
        /** Called after M2 verifies application access and attachment membership. */
        Optional<Pdf> readSubmittedPdf(long applicationId, long documentId);
        Optional<Document> describe(long documentId);
    }

    public record ApprovedApplication(long applicationId, long offerId, UUID studentId, long universityId,
                                      LocalDate startDate, LocalDate endDate) { }

    public interface Internships {
        boolean overlapsNonCancelled(UUID studentId, LocalDate start, LocalDate end);
        /**
         * Create exactly one internship per application ID from the reserved dates.
         * Join the caller's transaction and throw on failure so approval rolls back with creation.
         */
        void createFromApproval(ApprovedApplication application);
    }

    public enum Event {
        ACCEPTED, REJECTED, STUDENT_CONFIRMED, APPROVED, UNIVERSITY_REJECTED, APPLICATION_WITHDRAWN, INTERNSHIP_CANCELLED
    }

    public interface Notifications {
        /** Persist or enqueue in the caller's transaction. External delivery follows commit. */
        void notifyUser(UUID recipient, Event event, long applicationId, String reason);
    }
}
