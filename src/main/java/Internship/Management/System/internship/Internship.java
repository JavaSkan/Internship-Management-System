package Internship.Management.System.internship;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "internships")
public class Internship {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long internshipId;

    @Column(name = "application_id", nullable = false, unique = true, updatable = false)
    private long applicationId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "company_id", nullable = false)
    private long companyId;

    @Column(name = "university_id", nullable = false)
    private long universityId;

    @Column(name = "offer_id", nullable = false)
    private long offerId;

    @Column(name = "assigned_recruiter_id", nullable = false)
    private UUID assignedRecruiterId;

    private String subject;

    @Column(name = "start_date", nullable = false, updatable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false, updatable = false)
    private LocalDate endDate;

    @Column(name = "confirmed_at", nullable = false, updatable = false)
    private LocalDateTime confirmedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InternshipStatus status;

    protected Internship() {
    }

    public Long getInternshipId() { return internshipId; }
    public long getApplicationId() { return applicationId; }
    public UUID getStudentId() { return studentId; }
    public long getCompanyId() { return companyId; }
    public long getUniversityId() { return universityId; }
    public long getOfferId() { return offerId; }
    public UUID getAssignedRecruiterId() { return assignedRecruiterId; }
    public String getSubject() { return subject; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public LocalDateTime getConfirmedAt() { return confirmedAt; }
    public InternshipStatus getStatus() { return status; }
}
