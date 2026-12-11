package Internship.Management.System.application;

import Internship.Management.System.account.Student;
import Internship.Management.System.offer.InternshipOffer;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

import java.time.LocalDate;

@Entity
public class Application {
    @Id
    private Long applicationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "offer_id", nullable = false)
    private InternshipOffer offer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    @Enumerated(EnumType.STRING)
    private ApplicationStatus status = ApplicationStatus.PENDING;

    private LocalDate reservedStartDate;
    private LocalDate reservedEndDate;

    public Long getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(Long applicationId) {
        this.applicationId = applicationId;
    }

    public InternshipOffer getOffer() {
        return offer;
    }

    public void setOffer(InternshipOffer offer) {
        this.offer = offer;
    }

    public Student getStudent() {
        return student;
    }

    public void setStudent(Student student) {
        this.student = student;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public void setStatus(ApplicationStatus status) {
        this.status = status;
    }

    public LocalDate getReservedStartDate() {
        return reservedStartDate;
    }

    public LocalDate getReservedEndDate() {
        return reservedEndDate;
    }

    public void reserveDates(LocalDate start, LocalDate end) {
        reservedStartDate = start;
        reservedEndDate = end;
    }

    public boolean cancelOnArchive() {
        if (status == null) {
            throw new IllegalStateException("Application status is required before archiving its offer.");
        }
        return switch (status) {
            case PENDING, ACCEPTED, STUDENT_CONFIRMED -> {
                status = ApplicationStatus.CANCELLED;
                reservedStartDate = null;
                reservedEndDate = null;
                yield true;
            }
            default -> false;
        };
    }
}
