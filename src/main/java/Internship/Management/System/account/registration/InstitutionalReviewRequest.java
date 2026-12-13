package Internship.Management.System.account.registration;
import Internship.Management.System.account.*;
import jakarta.persistence.*;
import java.util.Objects;
import java.util.UUID;
/** M1 record for SD02's pending institutional review; decisions remain SD05 work. */
@Entity
@Table(name="institutional_review_requests")
public class InstitutionalReviewRequest {
    @Id
    @Column(name = "request_id")
    private UUID requestId;
    @OneToOne(optional=false, fetch=FetchType.LAZY)
    @JoinColumn(name="applicant_id",nullable=false,unique=true)
    private User applicant;
    @ManyToOne(optional=false, fetch=FetchType.LAZY)
    @JoinColumn(name="reviewer_id",nullable=false)
    private User reviewer;
    @Column(nullable=false) private Long organizationId;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private UserType accountType;
    protected InstitutionalReviewRequest() { }
    public InstitutionalReviewRequest(User applicant, User reviewer) {
        this.applicant=Objects.requireNonNull(applicant); this.reviewer=Objects.requireNonNull(reviewer);
        if (!(applicant instanceof Student || applicant instanceof CompanyRecruiter)
                || !applicant.getEmailVerified() || applicant.getAccountStatus()!=AccountStatus.PENDING)
            throw new IllegalArgumentException("A verified pending student or recruiter is required");
        var context=Objects.requireNonNull(applicant.getRegistrationContext());
        if (context.mode()!=RegistrationContext.OrganizationMode.EXISTING_ORGANIZATION)
            throw new IllegalArgumentException("An existing organization is required");
        requestId=UUID.randomUUID(); organizationId=context.organizationId(); accountType=applicant.getUserType();
    }
    public UUID getRequestId() { return requestId; }
    public User getApplicant() { return applicant; }
    public User getReviewer() { return reviewer; }
    public Long getOrganizationId() { return organizationId; }
    public UserType getAccountType() { return accountType; }
}
