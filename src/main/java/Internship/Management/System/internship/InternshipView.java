package Internship.Management.System.internship;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class InternshipView {
    private InternshipView() { }

    public record Summary(long id, long applicationId, String offerTitle, String companyName, String studentName,
                          LocalDate startDate, LocalDate endDate, InternshipStatus status) { }
    public record Details(Summary internship, String subject, LocalDateTime confirmedAt, int durationInDays,
                          String cancellationReason, boolean canCancel) { }
    public record Page(List<Summary> internships, boolean canManage) { }
}
