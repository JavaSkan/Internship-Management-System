package Internship.Management.System.internship;

import java.time.LocalDate;
import java.util.UUID;

public interface IInternshipManagement {
    /**
     * Call inside the university decision transaction, after verifying authority and changing
     * the application to APPROVED. Supply the dates reserved at student confirmation.
     */
    Internship createFromApprovedApplication(ApprovedApplication application);

    boolean hasDateConflict(UUID studentId, LocalDate startDate, LocalDate endDate);

    record ApprovedApplication(long applicationId, UUID studentId, long companyId, long universityId,
                               UUID assignedRecruiterId, long offerId, String subject,
                               LocalDate reservedStart, LocalDate reservedEnd) {
    }
}
