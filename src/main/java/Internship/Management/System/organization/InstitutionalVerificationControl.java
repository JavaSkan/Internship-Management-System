package Internship.Management.System.organization;

import Internship.Management.System.account.AccountRegistry;
import Internship.Management.System.account.AccountStatus;
import Internship.Management.System.account.Administrator;
import Internship.Management.System.account.CompanyAdmin;
import Internship.Management.System.account.CompanyRecruiter;
import Internship.Management.System.account.ProfileData;
import Internship.Management.System.account.Student;
import Internship.Management.System.account.UniversityAdmin;
import Internship.Management.System.account.User;
import Internship.Management.System.account.access.AccessLevel;
import Internship.Management.System.account.access.Session;
import Internship.Management.System.account.registration.RegistrationOrganizations;
import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.organization.succession.SuccessionStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class InstitutionalVerificationControl {
    private final AccountRegistry accounts;
    private final RegistrationOrganizations organizations;
    private INotificationManagement notifications;

    public InstitutionalVerificationControl(AccountRegistry accounts, RegistrationOrganizations organizations) {
        this.accounts = accounts;
        this.organizations = organizations;
    }

    public List<PendingRequest> getPendingRequests(Organization organization) {
        Organization ownOrganization = validateRequest().organization();
        if (!sameOrganization(ownOrganization, organization)) {
            throw denied();
        }
        return pendingRequests(ownOrganization);
    }

    public List<PendingRequest> getPendingRequests() {
        return pendingRequests(validateRequest().organization());
    }

    private List<PendingRequest> pendingRequests(Organization ownOrganization) {
        return accounts.findPendingMembers(ownOrganization).stream()
                .filter(user -> isPendingMember(user, ownOrganization))
                .map(user -> {
                    ProfileData profile = user.getPersonalData();
                    return new PendingRequest(user.getUserId(), profile.firstName(), profile.lastName());
                })
                .toList();
    }

    public ProfileData getUserDetails(User user) {
        return getUserDetailsById(user == null ? null : user.getUserId());
    }

    public ProfileData getUserDetailsById(UUID userId) {
        return validateRequest(userId).getPersonalData();
    }

    private User validateRequest(UUID userId) {
        Organization organization = validateRequest().organization();
        if (userId == null) {
            throw new RequestUnavailableException();
        }
        return accounts.findPendingMembers(organization).stream()
                .filter(member -> userId.equals(member.getUserId()))
                .filter(member -> isPendingMember(member, organization))
                .findFirst()
                .orElseThrow(RequestUnavailableException::new);
    }

    @Autowired(required = false)
    public void setNotificationManagement(INotificationManagement notifications) {
        this.notifications = notifications;
    }

    @Transactional
    public void submitDecision(User user, Decision decision) {
        submitDecisionById(user == null ? null : user.getUserId(), decision);
    }

    @Transactional
    public void submitDecisionById(UUID userId, Decision decision) {
        User selected = validateRequest(userId);
        if (decision == null) throw new IllegalArgumentException("A verification decision is required");

        User pending = accounts.findByIdForDecision(selected.getUserId()).orElseThrow(DecisionConflictException::new);
        ReviewScope scope = validateRequest();
        if (!isPendingMember(pending, scope.organization()) || accounts.findPendingMembers(scope.organization()).stream()
                .noneMatch(member -> pending.getUserId().equals(member.getUserId()))) {
            throw new DecisionConflictException();
        }
        if (notifications == null) {
            throw new UnsupportedOperationException("M5 INotificationManagement is unavailable");
        }

        switch (scope.administrator()) {
            case UniversityAdmin admin when pending instanceof Student student -> {
                if (decision == Decision.ACCEPT) admin.verifyStudent(student);
                else admin.rejectStudent(student);
            }
            case CompanyAdmin admin when pending instanceof CompanyRecruiter recruiter -> {
                if (decision == Decision.ACCEPT) admin.verifyRecruiter(recruiter);
                else admin.rejectRecruiter(recruiter);
            }
            default -> throw denied();
        }
        notifications.notifyUser(pending, "VERIFICATION_DECIDED", pending.getAccountStatus());
    }

    private ReviewScope validateRequest() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof Session session)
                || session.getAccess() != AccessLevel.ADMINISTRATION) {
            throw denied();
        }
        User user = accounts.findById(session.getUserId()).orElseThrow(InstitutionalVerificationControl::denied);
        if (!(user instanceof Administrator) || !user.isActive()
                || authentication.getAuthorities().stream().noneMatch(a -> AccessLevel.ADMINISTRATION.name().equals(a.getAuthority()))
                || authentication.getAuthorities().stream().noneMatch(a -> ("ROLE_" + user.getUserType().name()).equals(a.getAuthority()))) {
            throw denied();
        }

        Organization organization = administratorOrganization(user);
        if (organization == null) {
            throw denied();
        }
        if (!(organizations instanceof IOrganizationManagement management)) {
            throw new UnsupportedOperationException("M3 current administrator lookup is unavailable");
        }
        Long organizationId = accounts.getOrganizationId(organization);
        Administrator current = organization instanceof University
                ? management.getUniversityAdministrator(organizationId)
                : management.getCompanyAdministrator(organizationId);
        if (current == null || !session.getUserId().equals(current.getUserId()) || !current.isActive()
                || !sameOrganization(organization, administratorOrganization(current))) {
            throw denied();
        }
        return new ReviewScope(current, organization);
    }

    private Organization administratorOrganization(User user) {
        if (user instanceof CompanyAdmin admin) {
            return admin.getCompany();
        }
        if (user instanceof UniversityAdmin admin
                && admin.getSuccessionStatus() != SuccessionStatus.PENDING
                && admin.getSuccessionStatus() != SuccessionStatus.REJECTED) {
            return admin.getUniversity();
        }
        return null;
    }

    private boolean isPendingMember(User user, Organization organization) {
        if (!user.getEmailVerified() || user.getAccountStatus() != AccountStatus.PENDING) {
            return false;
        }
        return switch (user) {
            case Student student -> sameOrganization(organization, student.getUniversity());
            case CompanyRecruiter recruiter -> sameOrganization(organization, recruiter.getCompany());
            default -> false;
        };
    }

    private boolean sameOrganization(Organization expected, Organization actual) {
        return ((expected instanceof University && actual instanceof University)
                || (expected instanceof Company && actual instanceof Company))
                && accounts.getOrganizationId(expected).equals(accounts.getOrganizationId(actual));
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Institutional verification request is unavailable");
    }

    public record PendingRequest(UUID userId, String firstName, String lastName) { }
    public enum Decision { ACCEPT, REJECT }

    static final class RequestUnavailableException extends AccessDeniedException {
        RequestUnavailableException() { super("Pending institutional verification request was not found"); }
    }

    static final class DecisionConflictException extends AccessDeniedException {
        DecisionConflictException() { super("Institutional verification request changed before the decision"); }
    }

    private record ReviewScope(Administrator administrator, Organization organization) { }
}
