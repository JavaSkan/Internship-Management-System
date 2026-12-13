package Internship.Management.System.organization.succession;
import Internship.Management.System.account.*;
import Internship.Management.System.account.registration.RegistrationContext;
import Internship.Management.System.organization.University;
import jakarta.persistence.*;
import java.util.Objects;
import java.util.UUID;
/** M1 candidature record. Approval/transfer operations belong to a later SD06 batch. */
@Entity
@Table(name="succession_requests")
public class SuccessionRequest {
    @Id
    @Column(name = "request_id")
    private UUID requestId;
    @ManyToOne(optional=false,fetch=FetchType.LAZY)
    @JoinColumn(name="candidate_id",nullable=false) private UniversityAdmin candidate;
    // M3 University is not an entity yet; never silently discard this relationship.
    @ManyToOne(optional=false, fetch=FetchType.LAZY)
    @JoinColumn(name="university_id", insertable=false, updatable=false)
    private University university;
    @Column(name="university_id", nullable=false) private Long universityId;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private SuccessionStatus status;
    protected SuccessionRequest() { }
    public SuccessionRequest(UniversityAdmin candidate, University university) {
        this.candidate=Objects.requireNonNull(candidate); this.university=Objects.requireNonNull(university);
        var context=Objects.requireNonNull(candidate.getRegistrationContext());
        if (!candidate.getEmailVerified() || candidate.getAccountStatus()!=AccountStatus.PENDING
                || candidate.getSuccessionStatus()!=SuccessionStatus.PENDING || candidate.getUniversity()!=null
                || context.mode()!=RegistrationContext.OrganizationMode.EXISTING_ORGANIZATION)
            throw new IllegalArgumentException("A verified pending university succession candidate is required");
        requestId=UUID.randomUUID(); universityId=context.organizationId(); status=SuccessionStatus.PENDING;
    }
    public UUID getRequestId() { return requestId; }
    public UniversityAdmin getCandidate() { return candidate; }
    public University getUniversity() { return university; }
    public Long getUniversityId() { return universityId; }
    public SuccessionStatus getStatus() { return status; }
    public void accept() { decide(SuccessionStatus.ACCEPTED); }
    public void reject() { decide(SuccessionStatus.REJECTED); }

    private void decide(SuccessionStatus decision) {
        if (status != SuccessionStatus.PENDING) throw new IllegalStateException("The succession request is already decided.");
        candidate.decideSuccession(decision);
        status = decision;
    }
}
