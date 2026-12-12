package Internship.Management.System.application;

import Internship.Management.System.application.ApplicationPorts.*;
import Internship.Management.System.application.submission.*;
import Internship.Management.System.application.submission.SubmissionRequest.FileSelection;
import Internship.Management.System.document.DocumentType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static Internship.Management.System.account.UserType.*;
import static Internship.Management.System.application.ApplicationException.Kind.*;
import static Internship.Management.System.application.ApplicationStatus.*;

@Service
public class ApplicationControl implements IApplicationManagement {
    public enum Decision { ACCEPT, APPROVE, REJECT }

    private final ApplicationRepository repository;
    private final Optional<Accounts> accounts;
    private final Optional<Offers> offers;
    private final Optional<Documents> documents;
    private final Optional<Internships> internships;
    private final Optional<Notifications> notifications;
    private final SubmissionCheck submission;

    public ApplicationControl(ApplicationRepository repository, Optional<Accounts> accounts, Optional<Offers> offers,
                              Optional<Documents> documents, Optional<Internships> internships,
                              Optional<Notifications> notifications) {
        this.repository = repository;
        this.accounts = accounts;
        this.offers = offers;
        this.documents = documents;
        this.internships = internships;
        this.notifications = notifications;
        submission = new ActiveStudentCheck(new OpenOfferCheck(
                id -> offers().findForUpdate(id).filter(Offer::open).isPresent(),
                new PriorApplicationCheck(this::hasUnwithdrawnApplication, new SubmissionFilesCheck(this::documents))));
    }

    public Account authenticatedAccount(Principal principal) {
        if (principal == null) throw new ApplicationException(UNAUTHENTICATED, "Sign in to continue.");
        return accounts().authenticatedAccount(principal.getName())
                .orElseThrow(() -> new ApplicationException(UNAUTHENTICATED, "Your account is unavailable. Sign in again."));
    }

    @Transactional(readOnly = true)
    public ApplicationView.Form getApplicationForm(Account student, long offerId) {
        SubmissionRequest request = new SubmissionRequest(student, offerId, null, null, List.of(), null);
        new ActiveStudentCheck(null).validate(request);
        Offer offer = offers().find(offerId).orElseThrow(() -> new ApplicationException(NOT_FOUND, "Offer not found."));
        new OpenOfferCheck(id -> offer.open(), new PriorApplicationCheck(this::hasUnwithdrawnApplication, null))
                .validate(request);
        var files = documents().profileDocuments(student.id()).stream()
                .filter(file -> student.id().equals(file.ownerId()) && file.profileFile() && file.pdf()
                        && file.size() > 0 && file.size() <= SubmissionFilesCheck.MAX_PDF_BYTES)
                .map(ApplicationControl::documentView)
                .toList();
        var cvs = filesOfType(files, DocumentType.CV);
        Long currentCv = documents().currentCvId(student.id())
                .filter(id -> cvs.stream().anyMatch(file -> file.id() == id)).orElse(null);
        return new ApplicationView.Form(new ApplicationView.Offer(offer.id(), offer.title(), offer.companyName(),
                offer.startDate(), offer.endDate()), cvs, filesOfType(files, DocumentType.COVER_LETTER),
                filesOfType(files, DocumentType.SUPPORTING_DOCUMENT), currentCv);
    }

    @Transactional
    public long submitApplication(SubmissionRequest request) {
        // Serialize submissions and confirmations for this student across concurrent requests.
        new ActiveStudentCheck(null).validate(request);
        lockStudent(request.student().id());
        Account student = accounts().find(request.student().id()).orElseThrow(ApplicationControl::forbidden);
        request = new SubmissionRequest(student, request.offerId(), request.cv(), request.coverLetter(),
                request.additionalFiles(), request.motivation());
        submission.validate(request);
        Application application = repository.saveAndFlush(Application.submit(student.id(), request.offerId(),
                student.universityId(), request.motivation(), now()));
        Map<Long, DocumentType> files = new LinkedHashMap<>();
        attach(application, request.cv(), DocumentType.CV, files);
        attach(application, request.coverLetter(), DocumentType.COVER_LETTER, files);
        for (FileSelection file : request.additionalFiles()) attach(application, file, DocumentType.SUPPORTING_DOCUMENT, files);
        application.attachSubmittedDocuments(files);
        return application.getApplicationId();
    }

    @Transactional(readOnly = true)
    public ApplicationView.Page getApplications(Account account, boolean acceptedOnly) {
        List<Application> applications = switch (account.type()) {
            case STUDENT -> acceptedOnly
                    ? repository.findByStudentIdAndStatusOrderBySubmittedAtDesc(account.id(), ACCEPTED)
                    : repository.findByStudentIdOrderBySubmittedAtDesc(account.id());
            case COMPANY_RECRUITER -> {
                requireActive(account);
                List<Long> assigned = offers().assignedOfferIds(account.id());
                yield assigned.isEmpty() ? List.of() : repository.findByOfferIdInOrderBySubmittedAtDesc(assigned);
            }
            case UNIVERSITY_ADMIN -> {
                requireUniversityAdministrator(account, account.universityId());
                yield repository.findByUniversityAtSubmissionIdAndStatusOrderBySubmittedAtDesc(account.universityId(), STUDENT_CONFIRMED);
            }
            default -> throw forbidden();
        };
        return new ApplicationView.Page(account.type(), applications.stream().map(this::summary).toList());
    }

    @Transactional(readOnly = true)
    public ApplicationView.Details getApplicationDetails(Account account, long applicationId) {
        Application application = findAndAuthorize(account, applicationId);
        var status = application.getStatus();
        String stage = switch (account.type()) {
            case UNIVERSITY_ADMIN -> "university";
            case COMPANY_RECRUITER -> "recruiter";
            default -> null;
        };
        boolean canReview = (account.type() == COMPANY_RECRUITER && status == PENDING)
                || (account.type() == UNIVERSITY_ADMIN && status == STUDENT_CONFIRMED);
        var attachments = application.getSubmittedDocuments();
        List<ApplicationView.Document> files = attachments.isEmpty() ? List.of() : attachments.keySet().stream()
                .map(id -> documents().describe(id)).flatMap(Optional::stream)
                .map(ApplicationControl::documentView).toList();
        StudentProfile profile = account.type() == COMPANY_RECRUITER && application.getStudentId() != null
                ? accounts().studentProfile(application.getStudentId()).orElse(null) : null;
        return new ApplicationView.Details(summary(application), application.getMotivation(), application.getRejectionReason(),
                application.getReservedStartDate(), application.getReservedEndDate(), application.getRecruiterDecisionAt(),
                application.getStudentConfirmedAt(), application.getUniversityDecisionAt(), files, profile, canReview,
                account.type() == STUDENT && account.active() && status == ACCEPTED,
                account.type() == STUDENT && status.isUnresolved(), stage);
    }

    @Transactional(readOnly = true)
    public Pdf readSubmittedDocument(Account account, long applicationId, long documentId) {
        Application application = findAndAuthorize(account, applicationId);
        if (!application.getSubmittedDocuments().containsKey(documentId)) throw documentNotFound();
        return documents().readSubmittedPdf(applicationId, documentId).orElseThrow(ApplicationControl::documentNotFound);
    }

    @Transactional
    public void withdrawApplication(Account student, long applicationId) {
        requireStudent(student);
        Application application = applicationForUpdate(applicationId, student.id());
        UUID priorConfirmer = application.getAcceptedBy();
        application.withdraw();
        if (priorConfirmer != null && !student.id().equals(priorConfirmer) && accounts().find(priorConfirmer).isPresent()) {
            notifyUsers(applicationId, Event.APPLICATION_WITHDRAWN, null, priorConfirmer);
        }
    }

    @Transactional
    public void confirmApplication(Account student, long applicationId) {
        requireStudent(student);
        requireActive(student);
        var key = transitionKey(applicationId);
        if (!student.id().equals(key.getStudentId())) throw forbidden();
        lockStudent(student.id());
        requireActive(accounts().find(student.id()).orElseThrow(ApplicationControl::forbidden));
        Offer offer = offerForUpdate(key.getOfferId());
        Application application = findForUpdate(applicationId);
        if (application.getStatus() != ACCEPTED) throw conflict("Only an accepted application can be confirmed.");
        Long universityId = application.getUniversityAtSubmissionId();
        if (universityId == null) throw conflict("The university for this application is unavailable.");
        LocalDate start = offer.startDate();
        LocalDate end = offer.endDate();
        if (start == null || end == null || !start.isBefore(end)) throw conflict("The offer dates are unavailable or invalid.");
        if (checkDateOverlap(student.id(), start, end)) throw conflict("These dates overlap a reservation or internship.");
        application.confirmByStudent(start, end, now());
        notifyUsers(applicationId, Event.STUDENT_CONFIRMED, null, offer.recruiterId(),
                accounts().universityAdministrator(universityId).orElse(null));
    }

    @Transactional
    public void submitDecision(Account account, long applicationId, Decision decision, String reason) {
        requireActive(account);
        if (account.type() != COMPANY_RECRUITER && account.type() != UNIVERSITY_ADMIN) throw forbidden();
        if (decision == null) throw new ApplicationException(INVALID, "Choose a decision.");
        var key = transitionKey(applicationId);
        lockStudent(key.getStudentId());
        Offer offer = offerForUpdate(key.getOfferId());
        Application application = findForUpdate(applicationId);
        Account current = accounts().find(account.id()).orElseThrow(ApplicationControl::forbidden);
        requireActive(current);
        if (current.type() == COMPANY_RECRUITER) {
            requireAssignedRecruiter(current, offer);
            recruiterDecision(application, decision, reason, current.id());
        } else {
            Long universityId = application.getUniversityAtSubmissionId();
            if (current.type() != UNIVERSITY_ADMIN || universityId == null || !universityId.equals(current.universityId())
                    || !accounts().lockUniversityAdministrator(universityId, current.id())) throw forbidden();
            universityDecision(application, offer.recruiterId(), decision, reason);
        }
    }

    private void recruiterDecision(Application application, Decision decision, String reason, UUID recruiter) {
        switch (decision) {
            case ACCEPT -> {
                application.accept(recruiter, now());
                notifyUsers(application.getApplicationId(), Event.ACCEPTED, null, application.getStudentId());
            }
            case REJECT -> {
                application.reject(reason, now());
                notifyUsers(application.getApplicationId(), Event.REJECTED, application.getRejectionReason(), application.getStudentId());
            }
            case APPROVE -> throw new ApplicationException(INVALID, "Recruiters can accept or reject an application.");
        }
    }

    private void universityDecision(Application application, UUID recruiter, Decision decision, String reason) {
        switch (decision) {
            case APPROVE -> {
                if (application.getStatus() != STUDENT_CONFIRMED) {
                    throw conflict("Only a student-confirmed application can be approved.");
                }
                var start = application.getReservedStartDate();
                var end = application.getReservedEndDate();
                if (start == null || end == null || !start.isBefore(end)) throw conflict("The reserved dates are unavailable.");
                var approved = new ApprovedApplication(application.getApplicationId(), application.getOfferId(),
                        application.getStudentId(), application.getUniversityAtSubmissionId(), start, end);
                application.approveByUniversity(now());
                internships().createFromApproval(approved);
                notifyUsers(application.getApplicationId(), Event.APPROVED, null, application.getStudentId(), recruiter);
            }
            case REJECT -> {
                application.rejectByUniversity(reason, now());
                notifyUsers(application.getApplicationId(), Event.UNIVERSITY_REJECTED, application.getRejectionReason(),
                        application.getStudentId(), recruiter);
            }
            case ACCEPT -> throw new ApplicationException(INVALID, "University administrators can approve or reject an application.");
        }
    }

    private boolean checkDateOverlap(UUID studentId, LocalDate start, LocalDate end) {
        return repository.hasOverlappingReservation(studentId, STUDENT_CONFIRMED, start, end)
                || internships().overlapsNonCancelled(studentId, start, end);
    }

    private boolean hasUnwithdrawnApplication(UUID studentId, long offerId) {
        return repository.existsByStudentIdAndOfferIdAndStatusNot(studentId, offerId, WITHDRAWN);
    }

    private void attach(Application application, FileSelection file, DocumentType type, Map<Long, DocumentType> files) {
        Long id = file.documentId();
        if (id == null) id = documents().storeForApplication(application.getApplicationId(), application.getStudentId(), type, file.upload());
        if (id <= 0 || files.putIfAbsent(id, type) != null) {
            throw new IllegalStateException("Document storage returned an invalid or duplicate attachment ID.");
        }
    }

    private Application findAndAuthorize(Account account, long applicationId) {
        Application application = repository.findById(applicationId).orElseThrow(ApplicationControl::applicationNotFound);
        switch (account.type()) {
            case STUDENT -> {
                if (!account.id().equals(application.getStudentId())) throw forbidden();
            }
            case COMPANY_RECRUITER -> requireAssignedRecruiter(account, offers().find(application.getOfferId()).orElseThrow(ApplicationControl::forbidden));
            case UNIVERSITY_ADMIN -> {
                requireUniversityAdministrator(account, application.getUniversityAtSubmissionId());
                var status = application.getStatus();
                if (status != STUDENT_CONFIRMED && status != APPROVED && status != UNIVERSITY_REJECTED) throw forbidden();
            }
            default -> throw forbidden();
        }
        return application;
    }

    private Application applicationForUpdate(long applicationId, UUID studentId) {
        if (!studentId.equals(transitionKey(applicationId).getStudentId())) throw forbidden();
        lockStudent(studentId);
        return findForUpdate(applicationId);
    }

    private ApplicationRepository.TransitionKey transitionKey(long applicationId) {
        return repository.findTransitionKey(applicationId).orElseThrow(ApplicationControl::applicationNotFound);
    }

    private Application findForUpdate(long applicationId) {
        return repository.findForUpdate(applicationId).orElseThrow(ApplicationControl::applicationNotFound);
    }

    private void lockStudent(UUID studentId) {
        if (studentId == null || repository.lockStudent(studentId).isEmpty()) throw forbidden();
    }

    private Offer offerForUpdate(long offerId) {
        return offers().findForUpdate(offerId).orElseThrow(() -> conflict("The internship offer is unavailable."));
    }

    private ApplicationView.Summary summary(Application application) {
        Offer offer = offers().find(application.getOfferId()).orElse(null);
        String studentName = application.getStudentId() == null ? null
                : accounts().find(application.getStudentId()).map(Account::displayName).orElse(null);
        return new ApplicationView.Summary(application.getApplicationId(), offer == null ? null : offer.title(),
                offer == null ? null : offer.companyName(), studentName, application.getStatus(), application.getSubmittedAt());
    }

    private void notifyUsers(long applicationId, Event event, String reason, UUID... recipients) {
        Set<UUID> unique = new LinkedHashSet<>();
        for (UUID recipient : recipients) if (recipient != null) unique.add(recipient);
        for (UUID recipient : unique) required(notifications, "Notifications").notifyUser(recipient, event, applicationId, reason);
    }

    private static void requireActive(Account account) {
        if (!account.active()) throw forbidden();
    }

    private static void requireStudent(Account account) {
        if (account.type() != STUDENT) throw forbidden();
    }

    private static void requireAssignedRecruiter(Account account, Offer offer) {
        requireActive(account);
        if (account.type() != COMPANY_RECRUITER || !Objects.equals(offer.recruiterId(), account.id())) throw forbidden();
    }

    private void requireUniversityAdministrator(Account account, Long universityId) {
        requireActive(account);
        if (account.type() != UNIVERSITY_ADMIN || universityId == null || !universityId.equals(account.universityId())
                || !accounts().isCurrentUniversityAdministrator(universityId, account.id())) throw forbidden();
    }

    private Accounts accounts() { return required(accounts, "Account Management"); }
    private Offers offers() { return required(offers, "Offer Management"); }
    private Documents documents() { return required(documents, "Document Management"); }
    private Internships internships() { return required(internships, "Internship Management"); }

    private static <T> T required(Optional<T> port, String name) {
        return port.orElseThrow(() -> new ApplicationException(UNAVAILABLE, name + " is not connected."));
    }

    private static ApplicationView.Document documentView(Document document) {
        return new ApplicationView.Document(document.id(), document.fileName(), document.type());
    }

    private static List<ApplicationView.Document> filesOfType(List<ApplicationView.Document> files, DocumentType type) {
        return files.stream().filter(file -> file.type() == type).toList();
    }

    private static LocalDateTime now() { return LocalDateTime.now(ZoneOffset.UTC); }

    private static ApplicationException conflict(String reason) { return new ApplicationException(CONFLICT, reason); }
    private static ApplicationException forbidden() { return new ApplicationException(FORBIDDEN, "You cannot access or change this application."); }
    private static ApplicationException applicationNotFound() { return new ApplicationException(NOT_FOUND, "Application not found."); }
    private static ApplicationException documentNotFound() { return new ApplicationException(NOT_FOUND, "Document not found."); }

    @Override
    @Transactional(readOnly = true)
    public boolean referencesOffer(long offerId) { return repository.existsByOfferId(offerId); }

    @Override
    @Transactional(readOnly = true)
    public boolean hasReservedDates(long offerId) { return repository.existsByOfferIdAndStatus(offerId, STUDENT_CONFIRMED); }

    @Override
    @Transactional(readOnly = true)
    public boolean referencesDocument(long documentId) { return repository.referencesDocument(documentId); }

    @Transactional(readOnly = true)
    public boolean canViewSubmittedDocument(Internship.Management.System.account.User reviewer, long documentId) {
        if (reviewer == null || !reviewer.isActive()) return false;
        Account account = accounts().find(reviewer.getUserId()).orElse(null);
        if (account == null || !account.active()) return false;
        for (long applicationId : repository.applicationIdsForDocument(documentId)) {
            try {
                findAndAuthorize(account, applicationId);
                return true;
            } catch (ApplicationException denied) {
                if (denied.kind() != FORBIDDEN && denied.kind() != NOT_FOUND) throw denied;
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public List<Long> studentSubmittedDocumentIds(UUID studentId) {
        return repository.findByStudentIdOrderBySubmittedAtDesc(studentId).stream()
                .flatMap(application -> application.getSubmittedDocuments().keySet().stream()).distinct().toList();
    }

    @Override
    @Transactional
    public void cancelUnresolvedForArchivedOffer(long offerId) {
        offers().findForUpdate(offerId).orElseThrow(() -> conflict("The internship offer is unavailable."));
        for (long id : repository.idsForOffer(offerId)) {
            Application application = findForUpdate(id);
            if (application.getStatus().isUnresolved()) application.cancelOnArchive();
        }
    }

    @Override
    @Transactional
    public void prepareStudentErasure(UUID studentId) {
        if (repository.lockStudent(studentId).isEmpty()) return;
        repository.findByStudentId(studentId).forEach(Application::eraseStudent);
    }

    @Override
    @Transactional
    public void detachErasedRecruiter(UUID recruiterId) {
        repository.findByAcceptedBy(recruiterId).forEach(Application::detachRecruiter);
    }

    @Override
    @Transactional
    public void detachClosedUniversity(long universityId) {
        repository.findByUniversityAtSubmissionId(universityId).forEach(Application::detachUniversity);
    }

    @Transactional
    public List<Long> universityOfferIds(long universityId) {
        return repository.findByUniversityAtSubmissionId(universityId).stream().map(Application::getOfferId).distinct().toList();
    }
}
