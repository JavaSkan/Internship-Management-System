package Internship.Management.System.organization;

import Internship.Management.System.account.*;
import Internship.Management.System.account.registration.InstitutionalReviewRequest;
import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.notification.NotificationEvent;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InstitutionalVerificationControl {
    public record PendingMember(UUID id, String name, String email, UserType accountType) { }
    public record Member(UUID id, String name, String email, UserType accountType, AccountStatus status) { }

    private final AccountRegistry accounts;
    private final UserRepository users;
    private final EntityManager entities;
    private final INotificationManagement notifications;

    public InstitutionalVerificationControl(AccountRegistry accounts, UserRepository users, EntityManager entities,
                                            INotificationManagement notifications) {
        this.accounts = accounts;
        this.users = users;
        this.entities = entities;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<PendingMember> getPendingRequests(Principal principal) {
        User administrator = accounts.requireUser(principal);
        Organization organization = requireOrganization(administrator, LockModeType.NONE);
        return entities.createQuery("""
                select r from InstitutionalReviewRequest r join fetch r.applicant
                where r.reviewer.userId = :reviewer and r.applicant.accountStatus = :status
                order by r.applicant.createdAt
                """, InstitutionalReviewRequest.class).setParameter("reviewer", administrator.getUserId())
                .setParameter("status", AccountStatus.PENDING).getResultList().stream()
                .map(InstitutionalReviewRequest::getApplicant).filter(member -> belongsTo(member, organization))
                .map(member -> new PendingMember(member.getUserId(), member.getFirstName() + " " + member.getLastName(),
                        member.getEmail(), member.getUserType())).toList();
    }

    @Transactional(readOnly = true)
    public List<Member> getMembers(Principal principal) {
        Organization organization = requireOrganization(accounts.requireUser(principal), LockModeType.NONE);
        List<? extends User> members = organization instanceof Company company ? company.getRecruiters()
                : ((University) organization).getStudents();
        return members.stream().filter(User::getEmailVerified)
                .map(member -> new Member(member.getUserId(), member.getFirstName() + " " + member.getLastName(),
                        member.getEmail(), member.getUserType(), member.getAccountStatus())).toList();
    }

    @Transactional
    public void submitDecision(Principal principal, UUID memberId, AccountStatus decision) {
        if (decision != AccountStatus.ACTIVE && decision != AccountStatus.REJECTED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose accept or reject.");
        }
        User administrator = accounts.requireUser(principal);
        if (users.lockUser(memberId).isEmpty()) throw invalidRequest();
        Organization organization = requireOrganization(administrator, LockModeType.PESSIMISTIC_READ);
        InstitutionalReviewRequest request = entities.createQuery("""
                select r from InstitutionalReviewRequest r join fetch r.applicant
                where r.applicant.userId = :member and r.reviewer.userId = :reviewer
                """, InstitutionalReviewRequest.class).setParameter("member", memberId)
                .setParameter("reviewer", administrator.getUserId()).getSingleResultOrNull();
        if (request == null) throw invalidRequest();
        User member = request.getApplicant();
        if (!belongsTo(member, organization) || member.getAccountStatus() != AccountStatus.PENDING) throw invalidRequest();
        member.setAccountStatus(decision);
        notifications.notifyUser(member, NotificationEvent.VERIFICATION_DECIDED, decision);
        entities.remove(request);
    }

    private Organization requireOrganization(User administrator, LockModeType lock) {
        Organization organization = switch (administrator) {
            case CompanyAdmin companyAdmin when companyAdmin.getCompany() != null ->
                entities.find(Company.class, companyAdmin.getCompany().getCompanyId(), lock);
            case UniversityAdmin universityAdmin when universityAdmin.getUniversity() != null ->
                entities.find(University.class, universityAdmin.getUniversity().getUniversityId(), lock);
            default -> null;
        };
        if (!administrator.isActive() || organization == null
                || !administrator.getUserId().equals(organization.getAdministrator().getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Current administrator access is required.");
        }
        return organization;
    }

    private static boolean belongsTo(User member, Organization organization) {
        if (!member.getEmailVerified()) return false;
        return switch (member) {
            case Student student when organization instanceof University university ->
                student.getUniversity() != null && university.getUniversityId().equals(student.getUniversity().getUniversityId());
            case CompanyRecruiter recruiter when organization instanceof Company company ->
                recruiter.getCompany() != null && company.getCompanyId().equals(recruiter.getCompany().getCompanyId());
            default -> false;
        };
    }

    private static ResponseStatusException invalidRequest() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "This account has no pending request for your organization.");
    }
}
