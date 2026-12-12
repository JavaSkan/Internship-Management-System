package Internship.Management.System.organization.succession;

import Internship.Management.System.account.*;
import Internship.Management.System.application.IApplicationManagement;
import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.notification.NotificationEvent;
import Internship.Management.System.offer.IOfferManagement;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.Organization;
import Internship.Management.System.organization.University;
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
public class AdministrationTransferControl {
    public enum Action { CONFIRM, ACCEPT, REJECT, CANCEL }
    public record Successor(UUID id, String name, String email, boolean universityCandidate) { }

    private final AccountRegistry accounts;
    private final AccountControl erasure;
    private final UserRepository users;
    private final EntityManager entities;
    private final SuccessionRequestRepository requests;
    private final IOfferManagement offers;
    private final IApplicationManagement applications;
    private final INotificationManagement notifications;

    public AdministrationTransferControl(AccountRegistry accounts, AccountControl erasure, UserRepository users,
            EntityManager entities, SuccessionRequestRepository requests, IOfferManagement offers,
            IApplicationManagement applications, INotificationManagement notifications) {
        this.accounts = accounts;
        this.erasure = erasure;
        this.users = users;
        this.entities = entities;
        this.requests = requests;
        this.offers = offers;
        this.applications = applications;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<Successor> getEligibleSuccessors(Principal principal) {
        return switch (requireOrganization(accounts.requireUser(principal), LockModeType.NONE)) {
            case Company company -> users.findEligibleRecruiters(company.getCompanyId()).stream()
                    .map(user -> summary(user, false)).toList();
            case University university -> university.getPendingCandidates().stream()
                    .filter(user -> user.getEmailVerified() && user.getAccountStatus() == AccountStatus.PENDING)
                    .map(user -> summary(user, true)).toList();
            default -> throw forbidden();
        };
    }

    @Transactional
    public boolean submitAction(Principal principal, UUID selectedId, Action action) {
        if (action == Action.ACCEPT || action == Action.CONFIRM) erasure.requireErasureAvailable();
        User current = accounts.requireUser(principal);
        if (action == null) throw invalid();
        Organization organization = requireOrganization(current, LockModeType.PESSIMISTIC_WRITE);
        if (action == Action.CANCEL && organization instanceof Company) return false;
        if (selectedId == null || selectedId.equals(current.getUserId()) || users.lockUser(selectedId).isEmpty()) throw invalid();
        User selected = users.findById(selectedId).orElseThrow(AdministrationTransferControl::invalid);
        if (organization instanceof University university) {
            if (!(selected instanceof UniversityAdmin candidate) || !candidate.getEmailVerified()
                    || candidate.getAccountStatus() != AccountStatus.PENDING || candidate.getUniversity() != null) throw invalid();
            SuccessionRequest request = requests.findByCandidateUserIdAndUniversityIdAndStatus(
                    selectedId, university.getUniversityId(), SuccessionStatus.PENDING).orElseThrow(AdministrationTransferControl::invalid);
            if (action == Action.REJECT) {
                request.reject();
                notifications.notifyUser(candidate, NotificationEvent.SUCCESSION_REJECTED, null);
                return false;
            }
            if (action != Action.ACCEPT) throw invalid();
            request.accept();
            university.assignAdministrator(candidate);
            complete(current, candidate, university);
            return true;
        }
        if (!(organization instanceof Company company) || action != Action.CONFIRM
                || !(selected instanceof CompanyRecruiter recruiter) || !recruiter.isActive() || recruiter.getCompany() == null
                || !company.getCompanyId().equals(recruiter.getCompany().getCompanyId())) throw invalid();
        UUID outgoingId = current.getUserId();
        long companyId = company.getCompanyId();
        offers.detachRecruiterReferences(selectedId);
        applications.detachErasedRecruiter(selectedId);
        CompanyAdmin successor = accounts.replaceRecruiterWithAdmin(recruiter);
        Company lockedCompany = entities.find(Company.class, companyId);
        User outgoing = users.findById(outgoingId).orElseThrow(AdministrationTransferControl::forbidden);
        lockedCompany.assignAdministrator(successor);
        complete(outgoing, successor, lockedCompany);
        return true;
    }

    private void complete(User outgoing, Administrator successor, Organization organization) {
        successor.completeOrganizationCreation(organization);
        entities.flush();
        accounts.transferPendingReviews(outgoing, successor);
        accounts.revokeSessions(successor);
        erasure.prepareAccountDeletion(outgoing);
        erasure.deleteAccount(outgoing);
        notifications.notifyUser(successor, NotificationEvent.TRANSFER_COMPLETED, null);
    }

    private Organization requireOrganization(User current, LockModeType lock) {
        Organization organization = switch (current) {
            case CompanyAdmin admin when admin.getCompany() != null ->
                entities.find(Company.class, admin.getCompany().getCompanyId(), lock);
            case UniversityAdmin admin when admin.getUniversity() != null ->
                entities.find(University.class, admin.getUniversity().getUniversityId(), lock);
            default -> null;
        };
        if (!current.isActive() || organization == null
                || !current.getUserId().equals(organization.getAdministrator().getUserId())) throw forbidden();
        return organization;
    }

    private static Successor summary(User user, boolean universityCandidate) {
        return new Successor(user.getUserId(), user.getFirstName() + " " + user.getLastName(), user.getEmail(), universityCandidate);
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "This account is not eligible for the requested transfer action.");
    }

    private static ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Current administrator access is required.");
    }
}
