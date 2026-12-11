package Internship.Management.System.offer;

import Internship.Management.System.account.AccountStatus;
import Internship.Management.System.account.CompanyAdmin;
import Internship.Management.System.account.CompanyRecruiter;
import Internship.Management.System.account.Student;
import Internship.Management.System.account.User;
import Internship.Management.System.account.UserRepository;
import Internship.Management.System.application.Application;
import Internship.Management.System.application.ApplicationStatus;
import Internship.Management.System.internship.InternshipType;
import Internship.Management.System.notification.INotificationManagement.OfferEvent;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.CompanyRepository;
import Internship.Management.System.organization.University;
import Internship.Management.System.organization.UniversityRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferControlTest {
    @Mock
    private OfferRepository offers;

    @Mock
    private UserRepository users;

    @Mock
    private CompanyRepository companies;

    @Mock
    private UniversityRepository universities;

    @Mock
    private ApplicationEventPublisher events;

    @InjectMocks
    private OfferControl control;

    @Test
    void publishesOfferForAuthenticatedRecruitersOwnCompany() {
        var recruiter = activeRecruiter();
        var caller = authenticatedAs(recruiter);
        var details = validDetails();
        details.setStartDate(LocalDate.now());
        when(offers.saveAndFlush(any(InternshipOffer.class))).thenAnswer(invocation -> {
            InternshipOffer offer = invocation.getArgument(0);
            ReflectionTestUtils.setField(offer, "offerId", 12L);
            return offer;
        });

        var view = control.publishOffer(caller, details);

        var savedOffer = ArgumentCaptor.forClass(InternshipOffer.class);
        var calls = inOrder(offers, events);
        calls.verify(offers).saveAndFlush(savedOffer.capture());
        calls.verify(events).publishEvent(new OfferPublished(12L, 7L));
        assertThat(savedOffer.getValue().getOriginalAuthor()).isSameAs(recruiter);
        assertThat(savedOffer.getValue().getAssignedRecruiter()).isSameAs(recruiter);
        assertThat(savedOffer.getValue().getCompany()).isSameAs(recruiter.getCompany());
        assertThat(view.status()).isEqualTo(OfferStatus.OPEN);
        assertThat(view.publishedAt()).isNotNull();
        assertThat(view.startDate()).isEqualTo(details.getStartDate());
        assertThat(view.assignedRecruiterId()).isEqualTo(recruiter.getUserId());
        assertThat(view.isAvailable()).isTrue();
    }

    @Test
    void doesNotEmitHandoffWhenSavingFails() {
        var caller = authenticatedAs(activeRecruiter());
        when(offers.saveAndFlush(any(InternshipOffer.class)))
                .thenThrow(new DataIntegrityViolationException("Offer was not saved"));

        assertThatThrownBy(() -> control.publishOffer(caller, validDetails()))
                .isInstanceOf(DataIntegrityViolationException.class);
        verifyNoInteractions(events);
    }

    @Test
    void rejectsMissingDetailsAndBlankText() {
        var caller = authenticatedAs(activeRecruiter());
        rejectDetails(caller, null, "Offer details");
        var details = validDetails();
        details.setTitle(" ");
        rejectDetails(caller, details, "Title");
        details.setTitle("Platform internship");
        details.setDescription(" ");
        rejectDetails(caller, details, "Description");
        details.setDescription("Build a Spring service");
        details.setRequirements(null);
        rejectDetails(caller, details, "Requirements");
        details.setRequirements("Java");
        details.setLocation(" ");
        rejectDetails(caller, details, "Location");
    }

    @Test
    void rejectsMissingTypeAndTextThatExceedsTheCurrentColumnLength() {
        var caller = authenticatedAs(activeRecruiter());
        var details = validDetails();
        details.setInternshipType(null);
        rejectDetails(caller, details, "Internship type");
        details.setInternshipType(InternshipType.PFE);
        details.setDescription("x".repeat(256));
        rejectDetails(caller, details, "255");
    }

    @Test
    void rejectsMissingDatesPastStartsAndNonIncreasingRanges() {
        var caller = authenticatedAs(activeRecruiter());
        var details = validDetails();
        details.setEndDate(null);
        rejectDetails(caller, details, "dates are required");
        details.setEndDate(LocalDate.now().plusDays(1));
        details.setStartDate(LocalDate.now().minusDays(1));
        rejectDetails(caller, details, "in the past");
        details.setStartDate(details.getEndDate());
        rejectDetails(caller, details, "must be after");
        details.setStartDate(details.getEndDate().plusDays(1));
        rejectDetails(caller, details, "must be after");
    }

    @ParameterizedTest
    @EnumSource(value = AccountStatus.class, names = {"PENDING", "REJECTED"})
    void rejectsRecruiterWithoutInstitutionalApproval(AccountStatus status) {
        var recruiter = activeRecruiter();
        recruiter.setAccountStatus(status);

        rejectPublication(authenticatedAs(recruiter));
    }

    @Test
    void rejectsRecruiterWithoutVerifiedEmail() {
        var recruiter = activeRecruiter();
        recruiter.setEmailVerified(false);

        rejectPublication(authenticatedAs(recruiter));
    }

    @Test
    void rejectsRecruiterWithoutACompany() {
        var recruiter = activeRecruiter();
        recruiter.setCompany(null);

        rejectPublication(authenticatedAs(recruiter));
    }

    @Test
    void rejectsAnonymousUnknownAndNonRecruiterCallers() {
        rejectPublication(null);
        rejectPublication(() -> "not-an-account-uuid");
        var unknown = UUID.randomUUID();
        when(users.findById(unknown)).thenReturn(Optional.empty());
        rejectPublication(unknown::toString);
        rejectPublication(authenticatedAs(activeStudent()));
    }

    @Test
    void allowsAnActiveVerifiedRecruiterToOpenThePublishForm() {
        assertThat(control.canPublishOffer(authenticatedAs(activeRecruiter()))).isTrue();
        verifyNoInteractions(offers, events);
    }

    @Test
    void browsesAvailableOffersWhenSearchAndFiltersAreEmpty() {
        var caller = authenticatedAs(activeStudent());
        var open = publishedOffer(activeRecruiter());
        when(offers.findOpenOffers()).thenReturn(List.of(open));

        assertThat(control.searchOpenOffers(caller, " ", new OfferFilters(null, " ")))
                .singleElement().satisfies(view -> assertThat(view.isAvailable()).isTrue());
        assertThat(control.searchOpenOffers(caller, null, null)).hasSize(1);
    }

    @Test
    void trimsSearchUsesLiteralWildcardsAndCombinesFilters() {
        var caller = authenticatedAs(activeStudent());
        when(offers.findMatchingOpenOffers("%C!_100!%!!%", InternshipType.PFE, "Tunis"))
                .thenReturn(List.of(publishedOffer(activeRecruiter())));

        assertThat(control.searchOpenOffers(caller, " C_100%! ", new OfferFilters(InternshipType.PFE, " Tunis ")))
                .hasSize(1);
    }

    @Test
    void anUnmatchedSearchReturnsAnEmptyList() {
        var caller = authenticatedAs(activeStudent());
        when(offers.findMatchingOpenOffers("%missing%", null, null)).thenReturn(List.of());

        assertThat(control.searchOpenOffers(caller, "missing", null)).isEmpty();
    }

    @Test
    void rejectsBrowsingForAnonymousRecruitersAndInactiveStudents() {
        var student = activeStudent();
        student.setAccountStatus(AccountStatus.PENDING);
        assertThatThrownBy(() -> control.searchOpenOffers(null, null, null)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> control.searchOpenOffers(authenticatedAs(activeRecruiter()), null, null))
                .isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> control.searchOpenOffers(authenticatedAs(student), null, null))
                .isInstanceOf(SecurityException.class);
        verifyNoInteractions(offers);
    }

    @Test
    void looksUpOfferDetailsAndSeparatesHistoricalOffersFromDiscovery() {
        var caller = authenticatedAs(activeStudent());
        var active = publishedOffer(activeRecruiter());
        var closed = publishedOffer(activeRecruiter());
        closed.close();
        var detached = publishedOffer(activeRecruiter());
        detached.setCompany(null);
        when(offers.findById(1L)).thenReturn(Optional.of(active));
        when(offers.findById(2L)).thenReturn(Optional.of(closed));
        when(offers.findById(3L)).thenReturn(Optional.of(detached));
        when(offers.findById(4L)).thenReturn(Optional.empty());

        assertThat(control.getOpenOfferDetails(caller, 1L)).isPresent();
        assertThat(control.getOpenOfferDetails(caller, 2L)).isEmpty();
        assertThat(control.getOpenOfferDetails(caller, 3L)).isEmpty();
        assertThat(control.getOpenOfferDetails(caller, 4L)).isEmpty();
        assertThat(control.getOfferDetails(2L)).map(OfferView::status).contains(OfferStatus.CLOSED);
        assertThatThrownBy(() -> control.getOfferDetails(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> control.getOfferDetails(0L)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listsAssignmentsOfTheAuthenticatedRecruiterWithinTheirCompany() {
        var recruiter = activeRecruiter();
        var caller = authenticatedAs(recruiter);
        var sameCompany = publishedOffer(recruiter);
        sameCompany.close();
        var otherCompany = new Company();
        otherCompany.setCompanyId(8L);
        var wrongCompany = publishedOffer(recruiter);
        wrongCompany.setCompany(otherCompany);
        when(offers.findByAssignedRecruiter_UserId(recruiter.getUserId()))
                .thenReturn(List.of(sameCompany, wrongCompany));

        assertThat(control.getAssignedOffers(caller)).singleElement().satisfies(view -> {
            assertThat(view.status()).isEqualTo(OfferStatus.CLOSED);
            assertThat(view.companyId()).isEqualTo(7L);
        });
    }

    @Test
    void editsAnOfferWithReservedDatesWhenTheDatesStayUnchanged() {
        var recruiter = activeRecruiter();
        var offer = numberedOffer(1L, recruiter);
        var caller = authenticatedAs(recruiter);
        when(offers.findById(1L)).thenReturn(Optional.of(offer));
        when(offers.findForUpdate(1L)).thenReturn(Optional.of(offer));
        offer.getApplications().add(application(ApplicationStatus.STUDENT_CONFIRMED, activeStudent()));
        var publishedAt = offer.getPublishedAt();
        var changes = validDetails();
        changes.setStartDate(offer.getStartDate());
        changes.setEndDate(offer.getEndDate());
        changes.setTitle("New title");

        var management = control.getManagementDetails(caller, 1L);
        assertThat(management.datesLocked()).isTrue();
        assertThat(management.applicationCount()).isEqualTo(1);
        var edited = control.editOffer(caller, 1L, changes);

        assertThat(edited.title()).isEqualTo("New title");
        assertThat(edited.offerId()).isEqualTo(1L);
        assertThat(edited.publishedAt()).isEqualTo(publishedAt);
        assertThat(edited.status()).isEqualTo(OfferStatus.OPEN);
        assertThat(offer.getOriginalAuthor()).isSameAs(recruiter);
        assertThat(offer.getAssignedRecruiter()).isSameAs(recruiter);
        verifyNoInteractions(events);
    }

    @Test
    void rejectsInvalidEditsAndReservedDateChangesWithoutMutatingTheOffer() {
        var recruiter = activeRecruiter();
        var offer = numberedOffer(1L, recruiter);
        var caller = authenticatedAs(recruiter);
        when(offers.findForUpdate(1L)).thenReturn(Optional.of(offer));
        var changes = validDetails();
        changes.setDescription("");
        assertThatThrownBy(() -> control.editOffer(caller, 1L, changes))
                .isInstanceOf(IllegalArgumentException.class);

        changes.setDescription("Changed description");
        changes.setStartDate(offer.getStartDate().plusDays(7));
        offer.getApplications().add(application(ApplicationStatus.STUDENT_CONFIRMED, activeStudent()));
        assertThatThrownBy(() -> control.editOffer(caller, 1L, changes))
                .isInstanceOf(IllegalStateException.class);

        assertThat(offer.getDescription()).isEqualTo("Build a Spring service");
        assertThat(offer.getStartDate()).isBefore(changes.getStartDate());
        verifyNoInteractions(events);
    }

    @Test
    void recruiterCanReadPublicDetailsButCannotManageAnotherRecruitersOffer() {
        var offer = numberedOffer(1L, activeRecruiter());
        var caller = authenticatedAs(activeRecruiter());
        when(offers.findById(1L)).thenReturn(Optional.of(offer));
        when(offers.findForUpdate(1L)).thenReturn(Optional.of(offer));

        assertThat(control.getOpenOfferDetails(caller, 1L)).isPresent();
        assertThatThrownBy(() -> control.getManagementDetails(caller, 1L)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> control.editOffer(caller, 1L, validDetails())).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> control.closeOffer(caller, 1L)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> control.deleteOffer(caller, 1L, true)).isInstanceOf(SecurityException.class);
        assertThat(offer.getStatus()).isEqualTo(OfferStatus.OPEN);
        verify(offers, never()).delete(any(InternshipOffer.class));
        verifyNoInteractions(events);
    }

    @Test
    void onlyOpenOffersCanCloseAndOnlyClosedOffersCanReopen() {
        var recruiter = activeRecruiter();
        var offer = numberedOffer(1L, recruiter);
        var caller = authenticatedAs(recruiter);
        when(offers.findForUpdate(1L)).thenReturn(Optional.of(offer));

        assertThatThrownBy(() -> control.reopenOffer(caller, 1L)).isInstanceOf(IllegalStateException.class);
        assertThat(control.closeOffer(caller, 1L).status()).isEqualTo(OfferStatus.CLOSED);
        assertThatThrownBy(() -> control.closeOffer(caller, 1L)).isInstanceOf(IllegalStateException.class);
        assertThat(control.reopenOffer(caller, 1L).status()).isEqualTo(OfferStatus.OPEN);
        offer.archive();
        assertThatThrownBy(() -> control.reopenOffer(caller, 1L)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> control.editOffer(caller, 1L, validDetails())).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(events);
    }

    @Test
    void deletesConfirmedUnreferencedOfferAndRemovesItsReposts() {
        var recruiter = activeRecruiter();
        var offer = numberedOffer(1L, recruiter);
        var university = repost(offer);
        var caller = authenticatedAs(recruiter);
        when(offers.findForUpdate(1L)).thenReturn(Optional.of(offer));

        assertThatThrownBy(() -> control.deleteOffer(caller, 1L, false)).isInstanceOf(IllegalArgumentException.class);
        assertThat(university.getRepostedOffers()).containsExactly(offer);
        assertThat(control.deleteOffer(caller, 1L, true)).isEqualTo(IOfferManagement.Removal.DELETED);
        assertThat(university.getRepostedOffers()).isEmpty();
        verify(offers).delete(offer);
        verifyNoInteractions(events);
    }

    @Test
    void archivesReferencedOfferCancelsUnresolvedApplicationsAndNotifiesEachStudentOnce() {
        var recruiter = activeRecruiter();
        var offer = numberedOffer(1L, recruiter);
        var university = repost(offer);
        var caller = authenticatedAs(recruiter);
        var student = activeStudent();
        var pending = application(ApplicationStatus.PENDING, student);
        var confirmed = application(ApplicationStatus.STUDENT_CONFIRMED, student);
        var approved = application(ApplicationStatus.APPROVED, student);
        var rejected = application(ApplicationStatus.REJECTED, student);
        confirmed.reserveDates(offer.getStartDate(), offer.getEndDate());
        offer.getApplications().addAll(List.of(pending, confirmed, approved, rejected));
        when(offers.findForUpdate(1L)).thenReturn(Optional.of(offer));

        assertThat(control.deleteOffer(caller, 1L, true)).isEqualTo(IOfferManagement.Removal.ARCHIVED);
        assertThat(control.deleteOffer(caller, 1L, true)).isEqualTo(IOfferManagement.Removal.ARCHIVED);
        assertThat(offer.getStatus()).isEqualTo(OfferStatus.ARCHIVED);
        assertThat(offer.getApplications()).containsExactly(pending, confirmed, approved, rejected);
        assertThat(pending.getStatus()).isEqualTo(ApplicationStatus.CANCELLED);
        assertThat(confirmed.getStatus()).isEqualTo(ApplicationStatus.CANCELLED);
        assertThat(confirmed.getReservedStartDate()).isNull();
        assertThat(confirmed.getReservedEndDate()).isNull();
        assertThat(approved.getStatus()).isEqualTo(ApplicationStatus.APPROVED);
        assertThat(rejected.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(university.getRepostedOffers()).isEmpty();
        verify(offers, never()).delete(any(InternshipOffer.class));
        verify(events).publishEvent(new OfferNotification(OfferEvent.OFFER_ARCHIVED, Set.of(student.getUserId()), List.of(1L)));
        verifyNoMoreInteractions(events);
    }

    @Test
    void reassignsWholeBatchIncludingAnArchivedOrUnassignedOfferAndPreservesAuthorship() {
        var previous = activeRecruiter();
        var target = activeRecruiter();
        var first = numberedOffer(1L, previous);
        var second = numberedOffer(2L, previous);
        second.archive();
        second.setAssignedRecruiter(null);
        var caller = administratorOf(previous.getCompany());
        var selection = List.of(1L, 2L);
        when(users.findById(target.getUserId())).thenReturn(Optional.of(target));
        when(offers.findAllForUpdate(selection)).thenReturn(List.of(first, second));
        when(offers.findByCompany_CompanyId(7L)).thenReturn(List.of(first, second));
        when(users.findEligibleRecruiters(7L)).thenReturn(List.of(target));

        var options = control.getReassignmentOptions(caller);
        assertThat(options.offers()).hasSize(2);
        assertThat(options.recruiterIds()).containsExactly(target.getUserId());
        assertThat(control.reassignOffers(caller, selection, target.getUserId()))
                .extracting(OfferView::assignedRecruiterId).containsExactly(target.getUserId(), target.getUserId());
        assertThat(first.getOriginalAuthor()).isSameAs(previous);
        assertThat(second.getOriginalAuthor()).isSameAs(previous);
        assertThat(second.getStatus()).isEqualTo(OfferStatus.ARCHIVED);
        verify(events).publishEvent(new OfferNotification(OfferEvent.OFFERS_REASSIGNED,
                Set.of(target.getUserId()), selection));
    }

    @Test
    void rejectsWrongRoleAndFormerAdministrator() {
        var recruiter = activeRecruiter();
        var formerAdmin = activeAdmin();
        when(companies.findByCurrentAdministrator_UserId(formerAdmin.getUserId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> control.reassignOffers(authenticatedAs(recruiter), List.of(1L), recruiter.getUserId()))
                .isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> control.reassignOffers(authenticatedAs(formerAdmin), List.of(1L), recruiter.getUserId()))
                .isInstanceOf(SecurityException.class);
        verifyNoInteractions(offers, events);
    }

    @Test
    void rejectsIneligibleTargetsAndInvalidOrDuplicateIdsBeforeUpdating() {
        var recruiter = activeRecruiter();
        var caller = administratorOf(recruiter.getCompany());
        var pending = activeRecruiter();
        pending.setAccountStatus(AccountStatus.PENDING);
        var outsider = activeRecruiter();
        outsider.getCompany().setCompanyId(8L);
        when(users.findById(pending.getUserId())).thenReturn(Optional.of(pending));
        when(users.findById(outsider.getUserId())).thenReturn(Optional.of(outsider));

        assertThatThrownBy(() -> control.reassignOffers(caller, List.of(1L), pending.getUserId()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> control.reassignOffers(caller, List.of(1L), outsider.getUserId()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> control.reassignOffers(caller, List.of(0L), recruiter.getUserId()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> control.reassignOffers(caller, List.of(1L, 1L), recruiter.getUserId()))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(offers, events);
    }

    @Test
    void leavesEarlierOffersUnchangedWhenAnyBatchEntryFailsValidation() {
        var recruiter = activeRecruiter();
        var target = activeRecruiter();
        var caller = administratorOf(recruiter.getCompany());
        var first = numberedOffer(1L, recruiter);
        var foreign = numberedOffer(2L, activeRecruiter());
        foreign.getCompany().setCompanyId(8L);
        var alreadyAssigned = numberedOffer(3L, target);
        when(users.findById(target.getUserId())).thenReturn(Optional.of(target));
        when(offers.findAllForUpdate(List.of(1L, 2L))).thenReturn(List.of(first, foreign));
        when(offers.findAllForUpdate(List.of(1L, 3L))).thenReturn(List.of(first, alreadyAssigned));
        when(offers.findAllForUpdate(List.of(1L, 4L))).thenReturn(List.of(first));

        assertThatThrownBy(() -> control.reassignOffers(caller, List.of(1L, 2L), target.getUserId()))
                .isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> control.reassignOffers(caller, List.of(1L, 3L), target.getUserId()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> control.reassignOffers(caller, List.of(1L, 4L), target.getUserId()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(first.getAssignedRecruiter()).isSameAs(recruiter);
        verifyNoInteractions(events);
    }

    @Test
    void accountCleanupDetachesOnlyTheDepartingRecruiterAndChangesNoOfferStatus() {
        var departing = activeRecruiter();
        var remaining = activeRecruiter();
        var authored = numberedOffer(1L, departing);
        authored.reassignTo(remaining);
        var assigned = numberedOffer(2L, remaining);
        assigned.reassignTo(departing);
        when(offers.findRecruiterReferencesForUpdate(departing.getUserId())).thenReturn(List.of(authored, assigned));

        control.detachRecruiterReferences(departing.getUserId());

        assertThat(authored.getOriginalAuthor()).isNull();
        assertThat(authored.getAssignedRecruiter()).isSameAs(remaining);
        assertThat(assigned.getOriginalAuthor()).isSameAs(remaining);
        assertThat(assigned.getAssignedRecruiter()).isNull();
        assertThat(assigned.getStatus()).isEqualTo(OfferStatus.OPEN);
        assertThat(assigned.getCompany()).isSameAs(remaining.getCompany());
        verifyNoInteractions(events);
    }

    @Test
    void companyClosureReusesRemovalRulesAndDetachesRetainedOffers() {
        var recruiter = activeRecruiter();
        var unreferenced = numberedOffer(1L, recruiter);
        var retained = numberedOffer(2L, recruiter);
        var university = repost(retained);
        var student = activeStudent();
        var approved = application(ApplicationStatus.APPROVED, student);
        var pending = application(ApplicationStatus.PENDING, student);
        retained.getApplications().addAll(List.of(approved, pending));
        when(offers.findByCompany_CompanyIdOrderByOfferId(7L)).thenReturn(List.of(unreferenced, retained));

        assertThat(control.removeCompanyOffers(7L)).containsExactly(student.getUserId());

        verify(offers).delete(unreferenced);
        assertThat(retained.getStatus()).isEqualTo(OfferStatus.ARCHIVED);
        assertThat(retained.getCompany()).isNull();
        assertThat(retained.getAssignedRecruiter()).isNull();
        assertThat(retained.getOriginalAuthor()).isNull();
        assertThat(retained.getApplications()).containsExactly(approved, pending);
        assertThat(approved.getStatus()).isEqualTo(ApplicationStatus.APPROVED);
        assertThat(pending.getStatus()).isEqualTo(ApplicationStatus.CANCELLED);
        assertThat(university.getRepostedOffers()).isEmpty();
        verifyNoInteractions(events);
    }

    @Test
    void universityClosureRemovesOnlyThatUniversitysReposts() {
        var offer = numberedOffer(1L, activeRecruiter());
        var closing = repost(offer);
        var remaining = repost(offer);
        when(universities.findById(1L)).thenReturn(Optional.of(closing));

        control.removeUniversityReposts(1L);

        assertThat(closing.getRepostedOffers()).isEmpty();
        assertThat(remaining.getRepostedOffers()).containsExactly(offer);
        assertThat(offer.getRepostingUniversities()).containsExactly(remaining);
        assertThat(offer.getStatus()).isEqualTo(OfferStatus.OPEN);
        verifyNoInteractions(offers, events);
    }

    private Principal administratorOf(Company company) {
        var admin = activeAdmin();
        when(companies.findByCurrentAdministrator_UserId(admin.getUserId())).thenReturn(Optional.of(company));
        return authenticatedAs(admin);
    }

    private static CompanyAdmin activeAdmin() {
        var admin = new CompanyAdmin();
        admin.setUserId(UUID.randomUUID());
        admin.setAccountStatus(AccountStatus.ACTIVE);
        admin.setEmailVerified(true);
        return admin;
    }

    private static InternshipOffer numberedOffer(Long id, CompanyRecruiter recruiter) {
        var offer = publishedOffer(recruiter);
        ReflectionTestUtils.setField(offer, "offerId", id);
        return offer;
    }

    private static Application application(ApplicationStatus status, Student student) {
        var application = new Application();
        application.setStatus(status);
        application.setStudent(student);
        return application;
    }

    private static University repost(InternshipOffer offer) {
        var university = new University();
        university.getRepostedOffers().add(offer);
        offer.getRepostingUniversities().add(university);
        return university;
    }

    private void rejectPublication(Principal caller) {
        assertThat(control.canPublishOffer(caller)).isFalse();
        assertThatThrownBy(() -> control.publishOffer(caller, validDetails())).isInstanceOf(SecurityException.class);
        verifyNoInteractions(offers, events);
    }

    private void rejectDetails(Principal caller, OfferDetails details, String message) {
        assertThatThrownBy(() -> control.publishOffer(caller, details))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(message);
        verifyNoInteractions(offers, events);
    }

    private Principal authenticatedAs(User user) {
        UUID id = user.getUserId();
        when(users.findById(id)).thenReturn(Optional.of(user));
        return id::toString;
    }

    private static Student activeStudent() {
        var student = new Student();
        student.setUserId(UUID.randomUUID());
        student.setAccountStatus(AccountStatus.ACTIVE);
        student.setEmailVerified(true);
        return student;
    }

    private static CompanyRecruiter activeRecruiter() {
        var company = new Company();
        company.setCompanyId(7L);
        var recruiter = new CompanyRecruiter();
        recruiter.setUserId(UUID.randomUUID());
        recruiter.setAccountStatus(AccountStatus.ACTIVE);
        recruiter.setEmailVerified(true);
        recruiter.setCompany(company);
        return recruiter;
    }

    private static OfferDetails validDetails() {
        var details = new OfferDetails();
        details.setTitle("Platform internship");
        details.setDescription("Build a Spring service");
        details.setRequirements("Java");
        details.setLocation("Tunis");
        details.setInternshipType(InternshipType.PFE);
        details.setStartDate(LocalDate.now().plusDays(1));
        details.setEndDate(details.getStartDate().plusMonths(3));
        return details;
    }

    private static InternshipOffer publishedOffer(CompanyRecruiter recruiter) {
        var offer = new InternshipOffer(validDetails(), recruiter, recruiter.getCompany());
        offer.publish();
        return offer;
    }
}
