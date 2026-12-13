package Internship.Management.System.offer;

import Internship.Management.System.account.CompanyRecruiter;
import Internship.Management.System.application.Application;
import Internship.Management.System.internship.InternshipType;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.University;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Entity
@Table(name = "internship_offer")
public class InternshipOffer {
    @Id
    @GeneratedValue
    @Column(name = "offer_id")
    private Long offerId;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false)
    private String requirements;

    @Column(nullable = false)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InternshipType internshipType;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    @Column(nullable = false)
    private LocalDateTime publishedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OfferStatus status;

    // Archived offers may outlive their company, author, and assigned recruiter.

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "company_id", nullable = true)
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "original_author_id", nullable = true)
    private CompanyRecruiter originalAuthor;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "assigned_recruiter_id", nullable = true)
    private CompanyRecruiter assignedRecruiter;

    @OneToMany(mappedBy = "offer")
    private List<Application> applications = new ArrayList<>();

    @ManyToMany(mappedBy = "repostedOffers")
    private Set<University> repostingUniversities = new HashSet<>();

    protected InternshipOffer() {
    }

    public InternshipOffer(OfferDetails details, CompanyRecruiter recruiter, Company company) {
        copyDetails(details);
        this.originalAuthor = recruiter;
        this.assignedRecruiter = recruiter;
        this.company = company;
    }

    public void editOfferDetails(OfferDetails details) {
        if (status == OfferStatus.ARCHIVED) {
            throw new IllegalStateException("Archived offers cannot be edited.");
        }
        copyDetails(details);
    }

    private void copyDetails(OfferDetails details) {
        title = details.getTitle();
        description = details.getDescription();
        requirements = details.getRequirements();
        location = details.getLocation();
        internshipType = details.getInternshipType();
        startDate = details.getStartDate();
        endDate = details.getEndDate();
    }

    public void archive() {
        status = OfferStatus.ARCHIVED;
    }

    public void publish() {
        if (publishedAt != null) {
            throw new IllegalStateException("This offer has already been published.");
        }
        publishedAt = LocalDateTime.now();
        status = OfferStatus.OPEN;
    }

    public boolean isOpen() {
        return status == OfferStatus.OPEN;
    }

    public void close() {
        if (!isOpen()) {
            throw new IllegalStateException("Only open offers can be closed.");
        }
        status = OfferStatus.CLOSED;
    }

    public void reopen() {
        if (status != OfferStatus.CLOSED) {
            throw new IllegalStateException("Only closed offers can be reopened.");
        }
        status = OfferStatus.OPEN;
    }

    public void reassignTo(CompanyRecruiter targetHR) {
        assignedRecruiter = Objects.requireNonNull(targetHR, "Target recruiter is required.");
    }

    public Long getOfferId() {
        return offerId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getRequirements() {
        return requirements;
    }

    public void setRequirements(String requirements) {
        this.requirements = requirements;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public InternshipType getInternshipType() {
        return internshipType;
    }

    public void setInternshipType(InternshipType internshipType) {
        this.internshipType = internshipType;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public OfferStatus getStatus() {
        return status;
    }

    public Company getCompany() {
        return company;
    }

    public void setCompany(Company company) {
        this.company = company;
    }

    public CompanyRecruiter getOriginalAuthor() {
        return originalAuthor;
    }

    public void setOriginalAuthor(CompanyRecruiter originalAuthor) {
        this.originalAuthor = originalAuthor;
    }

    public CompanyRecruiter getAssignedRecruiter() {
        return assignedRecruiter;
    }

    public void setAssignedRecruiter(CompanyRecruiter assignedRecruiter) {
        this.assignedRecruiter = assignedRecruiter;
    }

    public List<Application> getApplications() {
        return applications;
    }

    public Set<University> getRepostingUniversities() {
        return repostingUniversities;
    }
}
