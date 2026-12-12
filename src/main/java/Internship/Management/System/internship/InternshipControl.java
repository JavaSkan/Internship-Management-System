package Internship.Management.System.internship;

import Internship.Management.System.account.UserType;
import Internship.Management.System.application.Application;
import Internship.Management.System.application.ApplicationException;
import Internship.Management.System.application.ApplicationPorts.*;
import Internship.Management.System.application.ApplicationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.Principal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static Internship.Management.System.account.UserType.COMPANY_RECRUITER;
import static Internship.Management.System.application.ApplicationException.Kind.*;

@Service
public class InternshipControl implements IInternshipManagement {
    private final InternshipRepository repository;
    private final ApplicationRepository applications;
    private final Optional<Accounts> accounts;
    private final Optional<Offers> offers;
    private final Optional<Notifications> notifications;
    private final Clock clock;

    public InternshipControl(InternshipRepository repository, ApplicationRepository applications, Optional<Accounts> accounts,
                             Optional<Offers> offers, Optional<Notifications> notifications, Clock clock) {
        this.repository = repository;
        this.applications = applications;
        this.accounts = accounts;
        this.offers = offers;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void createFromApproval(ApprovedApplication approval) {
        Application application = applications.findForUpdate(approval.applicationId())
                .orElseThrow(() -> new ApplicationException(NOT_FOUND, "The approved application was not found."));
        if (!application.isFullyApproved() || approval.studentId() == null
                || !Objects.equals(application.getStudentId(), approval.studentId())
                || !Objects.equals(application.getOfferId(), approval.offerId())
                || !Objects.equals(application.getUniversityAtSubmissionId(), approval.universityId())) {
            throw new ApplicationException(CONFLICT, "The internship does not match the approved application.");
        }

        var existing = repository.findByApplication_ApplicationId(approval.applicationId());
        if (existing.isPresent()) {
            Internship internship = existing.get();
            if (!internship.getStartDate().equals(approval.startDate()) || !internship.getEndDate().equals(approval.endDate())) {
                throw new ApplicationException(CONFLICT, "This application already has an internship with different dates.");
            }
            return;
        }
        repository.saveAndFlush(Internship.confirm(application, approval.startDate(), approval.endDate(), LocalDateTime.now(clock)));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean overlapsNonCancelled(UUID studentId, LocalDate start, LocalDate end) {
        return repository.overlaps(studentId, InternshipStatus.CONFIRMED, start, end);
    }

    public Account authenticatedAccount(Principal principal) {
        if (principal == null) throw new ApplicationException(UNAUTHENTICATED, "Sign in to continue.");
        return accounts().authenticatedAccount(principal.getName())
                .orElseThrow(() -> new ApplicationException(UNAUTHENTICATED, "Your account is unavailable. Sign in again."));
    }

    @Transactional(readOnly = true)
    public InternshipView.Page getInternships(Account account, boolean eligibleOnly) {
        boolean recruiter = account.type() == COMPANY_RECRUITER;
        if (eligibleOnly && !recruiter) throw forbidden();
        List<Internship> internships = switch (account.type()) {
            case STUDENT -> repository.findByApplication_StudentIdOrderByStartDateDesc(account.id());
            case COMPANY_RECRUITER -> {
                requireActiveRecruiter(account);
                List<Long> assigned = offers().assignedOfferIds(account.id());
                yield assigned.isEmpty() ? List.of() : repository.findByApplication_OfferIdInOrderByStartDateDesc(assigned);
            }
            case UNIVERSITY_ADMIN -> {
                requireUniversityAdministrator(account, account.universityId());
                yield repository.findByApplication_UniversityAtSubmissionIdOrderByStartDateDesc(account.universityId());
            }
            default -> throw forbidden();
        };
        LocalDate today = LocalDate.now(clock);
        List<InternshipView.Summary> visible = new ArrayList<>();
        for (Internship internship : internships) {
            if (eligibleOnly && !internship.canCancel(today)) continue;
            Offer offer = offerForView(internship);
            if (recruiter && (offer == null || !account.id().equals(offer.recruiterId()))) continue;
            visible.add(summary(internship, offer));
        }
        return new InternshipView.Page(List.copyOf(visible), recruiter);
    }

    @Transactional(readOnly = true)
    public InternshipView.Details getInternshipDetails(Account account, long id) {
        Internship internship = repository.findById(id).orElseThrow(InternshipControl::notFound);
        Application application = internship.getApplication();
        Offer offer;
        switch (account.type()) {
            case STUDENT -> {
                if (!account.id().equals(application.getStudentId())) throw forbidden();
                offer = offerForView(internship);
            }
            case COMPANY_RECRUITER -> {
                requireActiveRecruiter(account);
                offer = offerForView(internship);
                requireAssignedRecruiter(account, offer);
            }
            case UNIVERSITY_ADMIN -> {
                requireUniversityAdministrator(account, application.getUniversityAtSubmissionId());
                offer = offerForView(internship);
            }
            default -> throw forbidden();
        }
        return new InternshipView.Details(summary(internship, offer), internship.getSubject(), internship.getConfirmedAt(),
                internship.getDurationInDays(), internship.getCancellationReason(),
                account.type() == COMPANY_RECRUITER && internship.canCancel(LocalDate.now(clock)));
    }

    @Transactional
    public void cancelInternship(Account recruiter, long id, String reason) {
        requireActiveRecruiter(recruiter);
        long offerId = repository.findOfferId(id).orElseThrow(InternshipControl::notFound);
        Offer offer = offers().findForUpdate(offerId).orElseThrow(InternshipControl::forbidden);
        Account current = accounts().find(recruiter.id()).orElseThrow(InternshipControl::forbidden);
        requireAssignedRecruiter(current, offer);
        Internship internship = repository.findForUpdate(id).orElseThrow(InternshipControl::notFound);
        Application application = internship.getApplication();
        if (!application.isFullyApproved()) throw new ApplicationException(CONFLICT, "The application is no longer approved.");
        internship.cancel(reason, LocalDate.now(clock));
        notifyCancellation(internship);
    }

    private void notifyCancellation(Internship internship) {
        Application application = internship.getApplication();
        var recipients = new LinkedHashSet<UUID>();
        UUID studentId = application.getStudentId();
        if (studentId != null && accounts().find(studentId).isPresent()) recipients.add(studentId);
        Long universityId = application.getUniversityAtSubmissionId();
        if (universityId != null) accounts().universityAdministrator(universityId).ifPresent(recipients::add);
        for (UUID recipient : recipients) {
            required(notifications, "Notifications").notifyUser(recipient, Event.INTERNSHIP_CANCELLED,
                    application.getApplicationId(), internship.getCancellationReason());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasOngoingInternshipForStudent(UUID studentId) {
        LocalDate today = LocalDate.now(clock);
        return overlapsNonCancelled(studentId, today, today);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasOngoingInternshipsForUniversity(long universityId) {
        return repository.hasOngoingForUniversity(universityId, InternshipStatus.CONFIRMED, LocalDate.now(clock));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasOngoingInternshipsForOffers(Collection<Long> offerIds) {
        return !offerIds.isEmpty() && repository.hasOngoingForOffers(offerIds, InternshipStatus.CONFIRMED, LocalDate.now(clock));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Cancellation> cancelFutureInternshipsForAccountDeletion(UUID studentId) {
        if (applications.lockStudent(studentId).isEmpty()) return List.of();
        return prepareCleanup(repository.findByApplication_StudentIdOrderByInternshipId(studentId), true);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Cancellation> cancelFutureInternshipsForUniversityClosure(long universityId) {
        return prepareCleanup(repository.findByApplication_UniversityAtSubmissionIdOrderByInternshipId(universityId), false);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Cancellation> cancelFutureInternshipsForCompanyClosure(Collection<Long> offerIds) {
        if (offerIds.isEmpty()) return List.of();
        return prepareCleanup(repository.findByApplication_OfferIdInOrderByInternshipId(offerIds), false);
    }

    private List<Cancellation> prepareCleanup(List<Internship> internships, boolean accountDeletion) {
        LocalDate today = LocalDate.now(clock);
        if (internships.stream().anyMatch(internship -> internship.isOngoing(today))) {
            throw new ApplicationException(CONFLICT, "An ongoing internship must be resolved by its assigned recruiter before cleanup.");
        }
        List<Cancellation> cancelled = new ArrayList<>();
        for (Internship internship : internships) {
            if (internship.prepareForCleanup(today, accountDeletion)) {
                Application application = internship.getApplication();
                cancelled.add(new Cancellation(internship.getInternshipId(), application.getApplicationId(),
                        application.getOfferId(), application.getUniversityAtSubmissionId()));
            }
        }
        return List.copyOf(cancelled);
    }

    private Offer offerForView(Internship internship) {
        return offers().find(internship.getApplication().getOfferId()).orElse(null);
    }

    private InternshipView.Summary summary(Internship internship, Offer offer) {
        Application application = internship.getApplication();
        UUID studentId = application.getStudentId();
        String student = studentId == null ? null : accounts().find(studentId).map(Account::displayName).orElse(null);
        return new InternshipView.Summary(internship.getInternshipId(), application.getApplicationId(),
                offer == null ? null : offer.title(), offer == null ? null : offer.companyName(), student,
                internship.getStartDate(), internship.getEndDate(), internship.getStatus());
    }

    private static void requireActiveRecruiter(Account account) {
        if (account.type() != COMPANY_RECRUITER || !account.active()) throw forbidden();
    }

    private static void requireAssignedRecruiter(Account account, Offer offer) {
        requireActiveRecruiter(account);
        if (offer == null || !account.id().equals(offer.recruiterId())) throw forbidden();
    }

    private void requireUniversityAdministrator(Account account, Long universityId) {
        if (account.type() != UserType.UNIVERSITY_ADMIN || !account.active() || universityId == null
                || !universityId.equals(account.universityId())
                || !accounts().isCurrentUniversityAdministrator(universityId, account.id())) throw forbidden();
    }

    private Accounts accounts() { return required(accounts, "Account Management"); }
    private Offers offers() { return required(offers, "Offer Management"); }

    private static <T> T required(Optional<T> port, String owner) {
        return port.orElseThrow(() -> new ApplicationException(UNAVAILABLE, owner + " is not connected."));
    }

    private static ApplicationException forbidden() {
        return new ApplicationException(FORBIDDEN, "You cannot access or change this internship.");
    }

    private static ApplicationException notFound() {
        return new ApplicationException(NOT_FOUND, "Internship not found.");
    }
}
