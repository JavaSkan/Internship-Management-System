package Internship.Management.System.offer;

import Internship.Management.System.account.AccountStatus;
import Internship.Management.System.account.CompanyRecruiter;
import Internship.Management.System.account.Student;
import Internship.Management.System.account.User;
import Internship.Management.System.account.UserRepository;
import Internship.Management.System.internship.InternshipType;
import Internship.Management.System.organization.Company;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferControlTest {
    @Mock
    private OfferRepository offers;

    @Mock
    private UserRepository users;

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
