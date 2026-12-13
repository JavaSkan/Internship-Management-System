package Internship.Management.System.internship;

import Internship.Management.System.application.Application;
import Internship.Management.System.application.ApplicationException;
import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import static Internship.Management.System.application.ApplicationException.Kind.CONFLICT;
import static Internship.Management.System.application.ApplicationException.Kind.INVALID;

@Entity
@Table(name = "internships", uniqueConstraints =
        @UniqueConstraint(name = "internships_unique_application", columnNames = "application_id"))
public class Internship {
    private static final String ACCOUNT_DELETED = "Account deleted";
    private static final String ORGANIZATION_CLOSED = "Organization closed";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "internship_id")
    private Long internshipId;

    @Version
    @Column(name = "version")
    private long version;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false, updatable = false)
    private Application application;

    @Column(columnDefinition = "text")
    private String subject;

    @Column(nullable = false, updatable = false)
    private LocalDate startDate;

    @Column(nullable = false, updatable = false)
    private LocalDate endDate;

    @Column(nullable = false, updatable = false)
    private LocalDateTime confirmedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InternshipStatus status;

    @Column(columnDefinition = "text")
    private String cancellationReason;

    protected Internship() { }

    static Internship confirm(Application application, LocalDate start, LocalDate end, LocalDateTime confirmedAt) {
        if (start == null || end == null || !start.isBefore(end)) {
            throw new ApplicationException(INVALID, "The internship requires a valid reserved date range.");
        }
        Internship internship = new Internship();
        internship.application = Objects.requireNonNull(application);
        internship.startDate = start;
        internship.endDate = end;
        internship.confirmedAt = Objects.requireNonNull(confirmedAt);
        internship.status = InternshipStatus.CONFIRMED;
        return internship;
    }

    boolean canCancel(LocalDate today) {
        return status == InternshipStatus.CONFIRMED && !endDate.isBefore(today);
    }

    boolean isOngoing(LocalDate today) {
        return canCancel(today) && !startDate.isAfter(today);
    }

    void cancel(String reason, LocalDate today) {
        if (!canCancel(today)) throw new ApplicationException(CONFLICT, "This internship can no longer be cancelled.");
        if (reason == null || reason.isBlank()) throw new ApplicationException(INVALID, "Enter a cancellation reason.");
        status = InternshipStatus.CANCELLED;
        cancellationReason = reason.strip();
    }

    boolean prepareForCleanup(LocalDate today, boolean accountDeletion) {
        subject = null;
        if (!ACCOUNT_DELETED.equals(cancellationReason) && !ORGANIZATION_CLOSED.equals(cancellationReason)) {
            cancellationReason = null;
        }
        if (status != InternshipStatus.CONFIRMED || !startDate.isAfter(today)) return false;
        cancel(accountDeletion ? ACCOUNT_DELETED : ORGANIZATION_CLOSED, today);
        return true;
    }

    public int getDurationInDays() {
        return Math.toIntExact(ChronoUnit.DAYS.between(startDate, endDate) + 1);
    }

    public Long getInternshipId() { return internshipId; }
    public Application getApplication() { return application; }
    public String getSubject() { return subject; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public LocalDateTime getConfirmedAt() { return confirmedAt; }
    public InternshipStatus getStatus() { return status; }
    public String getCancellationReason() { return cancellationReason; }
}
