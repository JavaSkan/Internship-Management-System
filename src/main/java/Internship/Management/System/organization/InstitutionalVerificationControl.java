package Internship.Management.System.organization;

import Internship.Management.System.account.*;
import Internship.Management.System.account.registration.InstitutionalReviewRequest;
import Internship.Management.System.account.registration.RegistrationContext;
import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.notification.NotificationEvent;
import Internship.Management.System.organization.succession.SuccessionStatus;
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
    public record PendingRequest(UUID userId, String firstName, String lastName) { }
    public enum Decision { ACCEPT, REJECT }

    static final class RequestUnavailableException extends RuntimeException { }
    static final class DecisionConflictException extends RuntimeException { }

    private record ReviewScope(UUID reviewerId, Organization organization, Long organizationId) { }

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
        return pendingRequests(reviewScope(principal, LockModeType.NONE), null).stream()
                .map(InstitutionalReviewRequest::getApplicant)
                .map(member -> new PendingMember(member.getUserId(), member.getFirstName() + " " + member.getLastName(),
                        member.getEmail(), member.getUserType())).toList();
    }

    @Transactional(readOnly = true)
    public List<PendingRequest> getPendingRequestSummaries(Principal principal) {
        return pendingRequests(reviewScope(principal, LockModeType.NONE), null).stream()
                .map(InstitutionalReviewRequest::getApplicant)
                .map(member -> new PendingRequest(member.getUserId(), member.getFirstName(), member.getLastName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProfileData getUserDetailsById(Principal principal, UUID memberId) {
        ReviewScope scope = reviewScope(principal, LockModeType.NONE);
        if (memberId == null) throw new RequestUnavailableException();
        return pendingRequests(scope, memberId).stream().findFirst().orElseThrow(RequestUnavailableException::new)
                .getApplicant().getPersonalData();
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
        ReviewScope scope = reviewScope(principal, LockModeType.PESSIMISTIC_READ);
        if (!applyDecision(scope, memberId, decision)) throw invalidRequest();
    }

    @Transactional
    public void submitDecisionById(Principal principal, UUID memberId, Decision decision) {
        ReviewScope scope = reviewScope(principal, LockModeType.PESSIMISTIC_READ);
        if (memberId == null || pendingRequests(scope, memberId).isEmpty()) throw new RequestUnavailableException();
        AccountStatus status = switch (decision) {
            case ACCEPT -> AccountStatus.ACTIVE;
            case REJECT -> AccountStatus.REJECTED;
        };
        if (!applyDecision(scope, memberId, status)) throw new DecisionConflictException();
    }

    private boolean applyDecision(ReviewScope scope, UUID memberId, AccountStatus decision) {
        if (memberId == null || users.lockUser(memberId).isEmpty()) return false;
        InstitutionalReviewRequest request = pendingRequests(scope, memberId).stream().findFirst().orElse(null);
        if (request == null) return false;
        User member = request.getApplicant();
        entities.refresh(member);
        if (!eligible(request, scope)) return false;
        member.setAccountStatus(decision);
        notifications.notifyUser(member, NotificationEvent.VERIFICATION_DECIDED, decision);
        entities.remove(request);
        return true;
    }

    private List<InstitutionalReviewRequest> pendingRequests(ReviewScope scope, UUID memberId) {
        String query = """
                select r from InstitutionalReviewRequest r join fetch r.applicant
                where r.reviewer.userId = :reviewer and r.organizationId = :organization
                and r.applicant.accountStatus = :status and r.applicant.emailVerified = true
                """;
        if (memberId != null) query += " and r.applicant.userId = :member";
        var requests = entities.createQuery(query + " order by r.applicant.createdAt", InstitutionalReviewRequest.class)
                .setParameter("reviewer", scope.reviewerId()).setParameter("organization", scope.organizationId())
                .setParameter("status", AccountStatus.PENDING);
        if (memberId != null) requests.setParameter("member", memberId);
        return requests.getResultList().stream().filter(request -> eligible(request, scope)).toList();
    }

    private ReviewScope reviewScope(Principal principal, LockModeType lock) {
        User administrator = accounts.requireUser(principal);
        Organization organization = requireOrganization(administrator, lock);
        Long id = organization instanceof Company company ? company.getCompanyId() : ((University) organization).getUniversityId();
        return new ReviewScope(administrator.getUserId(), organization, id);
    }

    private Organization requireOrganization(User administrator, LockModeType lock) {
        Organization organization = switch (administrator) {
            case CompanyAdmin companyAdmin when companyAdmin.getCompany() != null ->
                entities.find(Company.class, companyAdmin.getCompany().getCompanyId(), lock);
            case UniversityAdmin universityAdmin when universityAdmin.getUniversity() != null
                    && universityAdmin.getSuccessionStatus() != SuccessionStatus.PENDING
                    && universityAdmin.getSuccessionStatus() != SuccessionStatus.REJECTED ->
                entities.find(University.class, universityAdmin.getUniversity().getUniversityId(), lock);
            default -> null;
        };
        Administrator incumbent = organization == null ? null : organization.getAdministrator();
        if (!administrator.isActive() || incumbent == null || !administrator.getUserId().equals(incumbent.getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Current administrator access is required.");
        }
        return organization;
    }

    private static boolean eligible(InstitutionalReviewRequest request, ReviewScope scope) {
        User member = request.getApplicant();
        var registration = member.getRegistrationContext();
        if (!member.getEmailVerified() || member.getAccountStatus() != AccountStatus.PENDING
                || request.getAccountType() != member.getUserType() || registration == null
                || registration.mode() != RegistrationContext.OrganizationMode.EXISTING_ORGANIZATION
                || !scope.organizationId().equals(registration.organizationId())) return false;
        Organization organization = scope.organization();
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
