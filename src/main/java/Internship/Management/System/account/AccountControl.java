package Internship.Management.System.account;

import Internship.Management.System.account.access.AccountPrincipal;
import Internship.Management.System.application.Application;
import Internship.Management.System.application.ApplicationRepository;
import Internship.Management.System.application.IApplicationManagement;
import Internship.Management.System.document.Document;
import Internship.Management.System.document.DocumentRepository;
import Internship.Management.System.document.storage.DocumentStorage;
import Internship.Management.System.internship.IInternshipManagement;
import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.notification.NotificationEvent;
import Internship.Management.System.offer.IOfferManagement;
import Internship.Management.System.offer.OfferRepository;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.CompanyRepository;
import Internship.Management.System.organization.University;
import Internship.Management.System.organization.UniversityRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.io.IOException;
import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountControl {
    @org.springframework.beans.factory.annotation.Value("${ims.accounts.erasure-enabled:false}")
    private boolean erasureEnabled;

    public void requireErasureAvailable() {
        if (!erasureEnabled) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Not implemented. M1 account erasure is unavailable on this database.");
        }
    }
    public enum DeletionStatus { DELETED, PENDING }

    private final UserRepository users;
    private final EntityManager entities;
    private final CompanyRepository companies;
    private final UniversityRepository universities;
    private final OfferRepository offers;
    private final ApplicationRepository applicationRecords;
    private final IApplicationManagement applications;
    private final IInternshipManagement internships;
    private final IOfferManagement offerManagement;
    private final DocumentRepository documents;
    private final DocumentStorage storage;
    private final INotificationManagement notifications;
    private final AccountRegistry registry;
    private record StudentCleanup(List<String> storageKeys, List<UUID> recipientIds) { }

    public AccountControl(UserRepository users, EntityManager entities, CompanyRepository companies,
                          UniversityRepository universities, OfferRepository offers, ApplicationRepository applicationRecords,
                          IApplicationManagement applications, IInternshipManagement internships,
                          IOfferManagement offerManagement, DocumentRepository documents, DocumentStorage storage,
                          INotificationManagement notifications, AccountRegistry registry) {
        this.users = users;
        this.entities = entities;
        this.companies = companies;
        this.universities = universities;
        this.offers = offers;
        this.applicationRecords = applicationRecords;
        this.applications = applications;
        this.internships = internships;
        this.offerManagement = offerManagement;
        this.documents = documents;
        this.storage = storage;
        this.notifications = notifications;
        this.registry = registry;
    }

    @Transactional(readOnly = true)
    public void checkDeletionEligibility(Principal principal, UUID targetId) {
        requireErasureAvailable();
        User caller = requireCaller(principal);
        User target = targetId == null ? caller : users.findById(targetId).orElseThrow(AccountControl::missing);
        authorize(caller, target, LockModeType.NONE);
        checkDeletionEligibility(target);
    }

    @Transactional
    public DeletionStatus requestDeletion(Principal principal, UUID targetId) {
        requireErasureAvailable();
        UUID callerId = authenticatedId(principal);
        User target = lockAccount(targetId == null ? callerId : targetId);
        User caller = requireCaller(callerId);
        authorize(caller, target, LockModeType.PESSIMISTIC_READ);
        AccountErasure erasure = entities.find(AccountErasure.class, target.getUserId());
        if (erasure == null) erasure = prepare(target, true);
        if (!erasure.storageKeys().isEmpty()) return DeletionStatus.PENDING;
        finish(target, erasure);
        return DeletionStatus.DELETED;
    }

    /** Internal hook for an already authorized SD06 or SD21 transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean prepareAccountDeletion(User account) {
        return prepareAccountDeletion(account, true);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean prepareAccountDeletion(User account, boolean individualDeletion) {
        requireErasureAvailable();
        User target = lockAccount(account.getUserId());
        AccountErasure erasure = entities.find(AccountErasure.class, target.getUserId());
        if (erasure == null) erasure = prepare(target, individualDeletion);
        return erasure.storageKeys().isEmpty();
    }

    /** Internal hook. File erasure must be acknowledged outside the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteAccount(User account) {
        User target = lockAccount(account.getUserId());
        AccountErasure erasure = entities.find(AccountErasure.class, target.getUserId());
        if (erasure == null || !erasure.storageKeys().isEmpty()) {
            throw conflict("Account erasure has not finished. Commit preparation before retrying deletion.");
        }
        finish(target, erasure);
    }

    @Transactional(readOnly = true)
    List<UUID> pendingErasures() {
        return entities.createQuery("select e.accountId from AccountErasure e order by e.accountId", UUID.class)
                .getResultList();
    }

    @Transactional(rollbackFor = IOException.class)
    public void retryErasure(UUID accountId) throws IOException {
        User target = lockAccountIfPresent(accountId);
        if (target == null) return;
        AccountErasure erasure = entities.find(AccountErasure.class, accountId);
        if (erasure == null) return;
        checkIncumbency(target);
        Set<String> keys = new LinkedHashSet<>(erasure.storageKeys());
        if (target instanceof Student student) {
            // A document upload that was already in flight can finish after the initial cleanup.
            Set<Long> lateDocuments = new LinkedHashSet<>();
            documents.findByProfileOwner(student).forEach(document -> lateDocuments.add(document.getDocumentId()));
            keys.addAll(detachDocuments(accountId, lateDocuments));
        }
        for (String key : keys) storage.delete(key);
        finish(target, erasure);
    }

    private AccountErasure prepare(User target, boolean individualDeletion) {
        checkDeletionEligibility(target);
        UUID id = target.getUserId();
        StudentCleanup cleanup = target instanceof Student student
                ? eraseStudent(student) : new StudentCleanup(List.of(), List.of());
        if (target instanceof CompanyRecruiter) {
            offerManagement.detachRecruiterReferences(id);
            applications.detachErasedRecruiter(id);
        }
        if (target instanceof UniversityAdmin) {
            entities.createQuery("delete from SuccessionRequest r where r.candidate.userId = :id")
                    .setParameter("id", id).executeUpdate();
        }
        entities.createQuery("delete from InstitutionalReviewRequest r where r.applicant.userId = :id")
                .setParameter("id", id).executeUpdate();
        notifications.purgeNotificationsOwnedBy(id);
        target.disableForErasure();
        registry.revokeSessions(target);
        var erasure = new AccountErasure(id, cleanup.storageKeys(), individualDeletion ? cleanup.recipientIds() : List.of());
        entities.persist(erasure);
        return erasure;
    }

    private StudentCleanup eraseStudent(Student student) {
        UUID id = student.getUserId();
        student.setCurrentCV(null);
        List<Application> records = applicationRecords.findByStudentIdOrderBySubmittedAtDesc(id);
        Set<Long> documentIds = new LinkedHashSet<>();
        documents.findByProfileOwner(student).forEach(document -> documentIds.add(document.getDocumentId()));
        records.forEach(record -> documentIds.addAll(record.getSubmittedDocuments().keySet()));

        Set<Long> offerIds = new LinkedHashSet<>();
        Set<Long> universityIds = new LinkedHashSet<>();
        for (Application record : records) {
            if (record.getStatus().isUnresolved()) {
                offerIds.add(record.getOfferId());
                if (record.getUniversityAtSubmissionId() != null) universityIds.add(record.getUniversityAtSubmissionId());
            }
        }
        for (var cancelled : internships.cancelFutureInternshipsForAccountDeletion(id)) {
            offerIds.add(cancelled.offerId());
            if (cancelled.universityId() != null) universityIds.add(cancelled.universityId());
        }

        applications.prepareStudentErasure(id);
        entities.flush();
        List<String> keys = detachDocuments(id, documentIds);
        entities.createNativeQuery("delete from company_followers where student_id = :id")
                .setParameter("id", id).executeUpdate();
        return new StudentCleanup(keys, survivingRecipients(offerIds, universityIds, id));
    }

    private List<String> detachDocuments(UUID studentId, Set<Long> documentIds) {
        List<String> keys = new ArrayList<>();
        for (Long documentId : documentIds.stream().sorted().toList()) {
            Document document = entities.find(Document.class, documentId, LockModeType.PESSIMISTIC_WRITE);
            if (document == null) continue;
            Student owner = document.getProfileOwner();
            if (owner != null && !studentId.equals(owner.getUserId())) continue;
            if (applications.referencesDocument(documentId)) {
                throw conflict("A document selected for erasure is still attached to another account's application.");
            }
            keys.add(document.getStorageKey());
            entities.remove(document);
        }
        return keys;
    }

    private List<UUID> survivingRecipients(Set<Long> offerIds, Set<Long> universityIds, UUID departing) {
        Set<UUID> recipients = new LinkedHashSet<>();
        offers.findAllById(offerIds).forEach(offer -> addRecipient(recipients, offer.getAssignedRecruiter()));
        universities.findAllById(universityIds).forEach(university -> addRecipient(recipients, university.getAdministrator()));
        recipients.remove(departing);
        return List.copyOf(recipients);
    }

    private static void addRecipient(Set<UUID> recipients, User recipient) {
        if (recipient != null) recipients.add(recipient.getUserId());
    }

    private void checkDeletionEligibility(User target) {
        checkIncumbency(target);
        if (target instanceof Student && internships.hasOngoingInternshipForStudent(target.getUserId())) {
            throw conflict("An ongoing internship must be resolved by its assigned recruiter before account deletion.");
        }
    }

    private void checkIncumbency(User target) {
        if ((target instanceof CompanyAdmin companyAdmin && companies.findByAdministrator(companyAdmin).isPresent())
                || (target instanceof UniversityAdmin universityAdmin && universities.findByAdministrator(universityAdmin).isPresent())) {
            throw conflict("Transfer administration to a successor before deleting this account.");
        }
        if (target instanceof Administrator && entities.createQuery("""
                select count(r) from InstitutionalReviewRequest r where r.reviewer.userId = :id
                """, Long.class).setParameter("id", target.getUserId()).getSingleResult() > 0) {
            throw conflict("Transfer outstanding institutional reviews before deleting this account.");
        }
    }

    private void authorize(User caller, User target, LockModeType lock) {
        UUID callerId = caller.getUserId();
        if (callerId.equals(target.getUserId())) return;
        if (caller.isActive() && caller instanceof UniversityAdmin && target instanceof Student student
                && student.getUniversity() != null) {
            University university = entities.find(University.class, student.getUniversity().getUniversityId(), lock);
            if (university != null && isAdministrator(university.getAdministrator(), callerId)) return;
        }
        if (caller.isActive() && caller instanceof CompanyAdmin && target instanceof CompanyRecruiter recruiter
                && recruiter.getCompany() != null) {
            Company company = entities.find(Company.class, recruiter.getCompany().getCompanyId(), lock);
            if (company != null && isAdministrator(company.getAdministrator(), callerId)) return;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot delete this account.");
    }

    private static boolean isAdministrator(Administrator administrator, UUID callerId) {
        return administrator != null && callerId.equals(administrator.getUserId()) && administrator.isActive();
    }

    private User requireCaller(Principal principal) {
        return requireCaller(authenticatedId(principal));
    }

    private static UUID authenticatedId(Principal principal) {
        if (!(principal instanceof Authentication authentication) || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AccountPrincipal account)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to delete an account.");
        }
        return account.getUserId();
    }

    private User requireCaller(UUID accountId) {
        return users.findById(accountId).filter(User::getEmailVerified)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to delete an account."));
    }

    private User lockAccount(UUID id) {
        User account = lockAccountIfPresent(id);
        if (account == null) throw missing();
        return account;
    }

    private User lockAccountIfPresent(UUID id) {
        if (entities.createNativeQuery("select user_id from ims_users where user_id = :id for update")
                .setParameter("id", id).getResultList().isEmpty()) return null;
        return entities.find(User.class, id);
    }

    private void finish(User target, AccountErasure erasure) {
        registry.erasePendingRegistration(target);
        for (User recipient : users.findAllById(erasure.recipientIds())) {
            if (recipient.isActive()) notifications.notifyUser(recipient, NotificationEvent.ACCOUNT_DELETION_EFFECT, null);
        }
        entities.remove(erasure);
        entities.flush();
        entities.remove(target);
        entities.flush();
    }

    private static ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found.");
    }
}
