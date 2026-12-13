package Internship.Management.System.offer;

import Internship.Management.System.account.AccountStatus;
import Internship.Management.System.account.CompanyAdmin;
import Internship.Management.System.account.CompanyRecruiter;
import Internship.Management.System.account.Student;
import Internship.Management.System.account.User;
import Internship.Management.System.account.UserRepository;
import Internship.Management.System.application.IApplicationManagement;
import Internship.Management.System.application.ApplicationPorts;
import Internship.Management.System.internship.InternshipType;
import Internship.Management.System.notification.NotificationEvent;
import Internship.Management.System.organization.Company;
import Internship.Management.System.organization.CompanyRepository;
import Internship.Management.System.organization.UniversityRepository;

import org.springframework.context.annotation.Lazy;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.Principal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@Transactional(readOnly = true)
public class OfferControl implements IOfferManagement, ApplicationPorts.Offers {

    private static final int BROWSE_PAGE_SIZE = 10;
    private static final long SEARCH_CACHE_NANOS = TimeUnit.SECONDS.toNanos(15);

    private final OfferRepository offers;
    private final UserRepository users;
    private final CompanyRepository companies;
    private final UniversityRepository universities;
    private final ApplicationEventPublisher events;
    private final IApplicationManagement applications;
    private List<SearchableOffer> searchableOffers = List.of();
    private long searchCacheExpiresAt = System.nanoTime();

    public OfferControl(
            OfferRepository offers,
            UserRepository users,
            CompanyRepository companies,
            UniversityRepository universities,
            ApplicationEventPublisher events,
            @Lazy IApplicationManagement applications) {

        this.offers = offers;
        this.users = users;
        this.companies = companies;
        this.universities = universities;
        this.events = events;
        this.applications = applications;
    }

    @Override
    public boolean canPublishOffer(Principal caller) {
        return eligibleRecruiter(caller).isPresent();
    }

    @Override public Optional<ApplicationPorts.Offer> find(long id) {
        return offers.findById(id).map(this::applicationOffer);
    }

    @Override @Transactional
    public Optional<ApplicationPorts.Offer> findForUpdate(long id) {
        return offers.findForUpdate(id).map(this::applicationOffer);
    }

    @Override public List<Long> assignedOfferIds(UUID recruiterId) {
        return offers.findByAssignedRecruiter_UserId(recruiterId).stream().map(InternshipOffer::getOfferId).toList();
    }

    private ApplicationPorts.Offer applicationOffer(InternshipOffer offer) {
        Company company = offer.getCompany();
        return new ApplicationPorts.Offer(offer.getOfferId(), offer.isOpen() && company != null,
                assignedRecruiterId(offer), offer.getTitle(), company == null ? null : company.getName(),
                offer.getStartDate(), offer.getEndDate());
    }

    @Override
    @Transactional
    public OfferView publishOffer(
            Principal caller, OfferDetails details) {

        CompanyRecruiter recruiter = requireRecruiter(caller);

        validateDetails(details);

        if (details.getStartDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException(
                    "The start date cannot be in the past.");
        }

        var offer = new InternshipOffer(
                details, recruiter, recruiter.getCompany());

        offer.publish();

        var saved = toView(offers.saveAndFlush(offer));

        events.publishEvent(new OfferPublished(
                saved.offerId(), saved.companyId()));

        return saved;
    }

    @Override
    public List<OfferView> searchOpenOffers(
            Principal caller,
            String keyword,
            OfferFilters filters) {

        requireStudent(caller);

        String pattern = keywordPattern(keyword);

        String location = filters == null
                ? null : trimmedOrNull(filters.location());

        InternshipType type = filters == null
                ? null : filters.internshipType();

        List<InternshipOffer> matches =
                pattern == null && type == null && location == null
                        ? offers.findOpenOffers()
                        : offers.findMatchingOpenOffers(
                        pattern, type, location);

        return matches.stream()
                .map(OfferControl::toView)
                .toList();
    }

    @Override
    public OfferBrowsePage browseOffers(Principal caller, String keyword, OfferFilters filters, int page) {
        if (page < 0 || page > Integer.MAX_VALUE / BROWSE_PAGE_SIZE) {
            throw new IllegalArgumentException("Invalid offers page.");
        }
        var account = authenticatedCaller(caller).orElseThrow(() ->
                new SecurityException("Sign in to browse offers."));
        Pageable request = PageRequest.of(page, BROWSE_PAGE_SIZE, Sort.by(Sort.Direction.DESC, "offerId"));
        return switch (account) {
            case Student student when canBrowse(student) -> browseOpenOffers(student, keyword, filters, request);
            case CompanyRecruiter recruiter when recruiter.isActive() && recruiter.getCompany() != null -> toBrowsePage(
                    offers.findByAssignedRecruiter_UserIdAndCompany_CompanyId(
                            recruiter.getUserId(), recruiter.getCompany().getCompanyId(), request), false);
            case CompanyAdmin admin when admin.isActive() -> toBrowsePage(
                    offers.findByCompany_CompanyId(administeredCompany(admin).getCompanyId(), request), false);
            default -> throw new SecurityException("You do not have access to browse offers.");
        };
    }

    private OfferBrowsePage browseOpenOffers(Student student, String keyword, OfferFilters filters, Pageable request) {
        String term = normalized(keyword);
        String location = normalized(filters.location());
        InternshipType type = filters.internshipType();
        if (term.isEmpty() && location.isEmpty() && type == null) {
            return toBrowsePage(offers.findByStatusAndCompanyIsNotNull(OfferStatus.OPEN, request), student.isActive());
        }
        var matches = openOffersForSearch().stream()
                .filter(offer -> offer.matches(term, location, type))
                .skip(request.getOffset())
                .limit(BROWSE_PAGE_SIZE + 1L)
                .map(offer -> offer.item(student.isActive()))
                .toList();
        return new OfferBrowsePage(matches.stream().limit(BROWSE_PAGE_SIZE).toList(), matches.size() > BROWSE_PAGE_SIZE);
    }

    private synchronized List<SearchableOffer> openOffersForSearch() {
        if (System.nanoTime() - searchCacheExpiresAt >= 0) {
            searchableOffers = offers.findOpenOffers().stream().map(offer -> new SearchableOffer(
                    browseItem(offer, false), normalized(offer.getTitle()), normalized(offer.getDescription()),
                    normalized(offer.getRequirements()), normalized(offer.getLocation()), offer.getInternshipType())).toList();
            searchCacheExpiresAt = System.nanoTime() + SEARCH_CACHE_NANOS;
        }
        return searchableOffers;
    }

    private static String normalized(String text) {
        return text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
    }

    private static OfferBrowsePage toBrowsePage(Slice<InternshipOffer> slice, boolean canApply) {
        return new OfferBrowsePage(slice.stream().map(offer -> browseItem(offer, canApply)).toList(), slice.hasNext());
    }

    private static OfferBrowsePage.Item browseItem(InternshipOffer offer, boolean canApply) {
        var company = offer.getCompany();
        return new OfferBrowsePage.Item(offer.getOfferId(), offer.getTitle(), company == null ? null : company.getName(),
                offer.getLocation(), offer.getStatus(), canApply && offer.isOpen() && company != null);
    }

    private record SearchableOffer(OfferBrowsePage.Item summary, String title, String description,
                                   String requirements, String location, InternshipType type) {
        boolean matches(String term, String location, InternshipType type) {
            return (location.isEmpty() || this.location.equals(location))
                    && (type == null || this.type == type)
                    && (title.contains(term) || description.contains(term) || requirements.contains(term));
        }

        OfferBrowsePage.Item item(boolean canApply) {
            return new OfferBrowsePage.Item(summary.id(), summary.title(), summary.companyName(), summary.location(),
                    summary.status(), canApply);
        }
    }

    @Override
    public Optional<OfferView> getOpenOfferDetails(
            Principal caller, Long offerId) {

        if (browseEligibleStudent(caller).isEmpty() &&
                recruiterWithCompany(activeCaller(caller)).isEmpty()) {

            throw new SecurityException(
                    "An eligible student or recruiter is required.");
        }

        return getOfferDetails(offerId)
                .filter(OfferView::isAvailable);
    }

    @Override
    public Optional<OfferView> getOfferDetails(Long offerId) {
        return offers.findById(validOfferId(offerId))
                .map(OfferControl::toView);
    }

    @Override
    public List<OfferView> getAssignedOffers(Principal caller) {

        CompanyRecruiter recruiter = requireRecruiter(caller);

        Long companyId = recruiter.getCompany().getCompanyId();

        return offers.findByAssignedRecruiter_UserId(
                        recruiter.getUserId())
                .stream()
                .map(OfferControl::toView)
                .filter(offer -> companyId.equals(offer.companyId()))
                .toList();
    }

    @Override
    public OfferManagementDetails getManagementDetails(
            Principal caller, Long offerId) {

        CompanyRecruiter recruiter = requireRecruiter(caller);

        var offer = offers.findById(validOfferId(offerId))
                .orElseThrow(() ->
                        new IllegalArgumentException("Offer not found."));

        requireAssignee(recruiter, offer);

        return new OfferManagementDetails(
                toView(offer),
                offer.getApplications().size(),
                datesLocked(offer));
    }

    @Override
    @Transactional
    public OfferView editOffer(
            Principal caller,
            Long offerId,
            OfferDetails details) {

        var offer = managedOfferForUpdate(caller, offerId);

        validateDetails(details);

        boolean datesChanged =
                !offer.getStartDate().equals(details.getStartDate())
                        || !offer.getEndDate().equals(details.getEndDate());

        if (datesChanged && datesLocked(offer)) {
            throw new IllegalStateException(
                    "Offer dates are locked by an application reservation or an unknown state.");
        }

        offer.editOfferDetails(details);

        return toView(offer);
    }

    @Override
    @Transactional
    public OfferView closeOffer(
            Principal caller, Long offerId) {

        var offer = managedOfferForUpdate(caller, offerId);

        offer.close();

        return toView(offer);
    }

    @Override
    @Transactional
    public OfferView reopenOffer(
            Principal caller, Long offerId) {

        var offer = managedOfferForUpdate(caller, offerId);

        offer.reopen();

        return toView(offer);
    }

    @Override
    @Transactional
    public Removal deleteOffer(
            Principal caller,
            Long offerId,
            boolean confirmed) {

        var offer = managedOfferForUpdate(caller, offerId);

        if (!confirmed) {
            throw new IllegalArgumentException(
                    "Offer removal must be confirmed.");
        }

        Set<UUID> recipients = new HashSet<>();

        Removal removal = archiveOrDelete(offer, recipients);

        if (!recipients.isEmpty()) {
            events.publishEvent(new OfferNotification(
                    NotificationEvent.OFFER_ARCHIVED,
                    Set.copyOf(recipients),
                    List.of(offerId)));
        }

        return removal;
    }

    @Override
    public OfferReassignmentOptions getReassignmentOptions(
            Principal caller) {

        Long companyId =
                administeredCompany(caller).getCompanyId();

        var companyOffers =
                offers.findByCompany_CompanyId(companyId)
                        .stream()
                        .map(OfferControl::toView)
                        .toList();

        var recruiterIds =
                users.findEligibleRecruiters(companyId)
                        .stream()
                        .map(User::getUserId)
                        .toList();

        return new OfferReassignmentOptions(
                companyOffers, recruiterIds);
    }

    @Override
    @Transactional
    public List<OfferView> reassignOffers(
            Principal caller,
            List<Long> offerIds,
            UUID targetRecruiterId) {

        Long companyId =
                administeredCompany(caller).getCompanyId();

        validateSelection(offerIds);

        if (targetRecruiterId == null) {
            throw new IllegalArgumentException(
                    "A target recruiter is required.");
        }

        var target = recruiterWithCompany(
                users.findById(targetRecruiterId)
                        .filter(User::isActive))
                .filter(recruiter ->
                        companyId.equals(
                                recruiter.getCompany().getCompanyId()))
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "The target must be an active, verified recruiter in your company."));

        var selected = offers.findAllForUpdate(offerIds);

        if (selected.size() != offerIds.size()) {
            throw new IllegalArgumentException(
                    "One or more selected offers do not exist.");
        }

        for (var offer : selected) {

            if (!companyId.equals(companyId(offer))) {
                throw new SecurityException(
                        "All selected offers must belong to your company.");
            }

            if (targetRecruiterId.equals(assignedRecruiterId(offer))) {
                throw new IllegalArgumentException(
                        "The target already manages one or more selected offers.");
            }
        }

        for (var offer : selected) {
            offer.reassignTo(target);
        }

        events.publishEvent(new OfferNotification(
                NotificationEvent.OFFERS_REASSIGNED,
                Set.of(targetRecruiterId),
                List.copyOf(offerIds)));

        return selected.stream()
                .map(OfferControl::toView)
                .toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void detachRecruiterReferences(UUID recruiterId) {

        if (recruiterId == null) {
            throw new IllegalArgumentException(
                    "A recruiter ID is required.");
        }

        for (var offer :
                offers.findRecruiterReferencesForUpdate(recruiterId)) {

            if (recruiterId.equals(assignedRecruiterId(offer))) {
                offer.setAssignedRecruiter(null);
            }

            if (offer.getOriginalAuthor() != null &&
                    recruiterId.equals(
                            offer.getOriginalAuthor().getUserId())) {

                offer.setOriginalAuthor(null);
            }
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Set<UUID> removeCompanyOffers(Long companyId) {

        if (companyId == null || companyId <= 0) {
            throw new IllegalArgumentException(
                    "A valid company ID is required.");
        }

        Set<UUID> affectedStudents = new HashSet<>();

        for (var offer :
                offers.findByCompany_CompanyIdOrderByOfferId(companyId)) {

            if (archiveOrDelete(offer, affectedStudents)
                    == Removal.ARCHIVED) {

                offer.setCompany(null);
                offer.setOriginalAuthor(null);
                offer.setAssignedRecruiter(null);
            }
        }

        return Set.copyOf(affectedStudents);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void removeUniversityReposts(Long universityId) {

        if (universityId == null || universityId <= 0) {
            throw new IllegalArgumentException(
                    "A valid university ID is required.");
        }

        var university = universities.findById(universityId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "University not found."));

        for (var offer :
                offers.findByRepostingUniversities_UniversityId(
                        universityId)) {

            university.removeOfferLink(offer);

            offer.getRepostingUniversities()
                    .remove(university);
        }
    }

    private Removal archiveOrDelete(
            InternshipOffer offer,
            Set<UUID> affectedStudents) {

        for (var university :
                List.copyOf(offer.getRepostingUniversities())) {

            university.removeOfferLink(offer);
        }

        offer.getRepostingUniversities().clear();

        if (!applications.referencesOffer(offer.getOfferId())) {

            offers.delete(offer);

            return Removal.DELETED;
        }

        for (var application : offer.getApplications()) {

            if (application.getStatus().isUnresolved() &&
                    application.getStudentId() != null) {

                affectedStudents.add(application.getStudentId());
            }
        }

        offer.archive();

        applications.cancelUnresolvedForArchivedOffer(
                offer.getOfferId());

        return Removal.ARCHIVED;
    }

    private InternshipOffer managedOfferForUpdate(
            Principal caller, Long offerId) {

        CompanyRecruiter recruiter = requireRecruiter(caller);

        var offer = offers.findForUpdate(validOfferId(offerId))
                .orElseThrow(() ->
                        new IllegalArgumentException("Offer not found."));

        requireAssignee(recruiter, offer);

        return offer;
    }

    private static void requireAssignee(
            CompanyRecruiter recruiter,
            InternshipOffer offer) {

        if (!recruiter.getUserId().equals(
                assignedRecruiterId(offer))
                || !recruiter.getCompany().getCompanyId()
                .equals(companyId(offer))) {

            throw new SecurityException(
                    "Only the assigned recruiter in the publishing company may manage this offer.");
        }
    }

    private Company administeredCompany(Principal caller) {

        var admin = activeCaller(caller)
                .filter(CompanyAdmin.class::isInstance)
                .map(CompanyAdmin.class::cast)
                .orElseThrow(() ->
                        new SecurityException(
                                "An active, verified company administrator is required."));

        return administeredCompany(admin);
    }

    private Company administeredCompany(CompanyAdmin admin) {
        return companies.findByAdministrator(admin)
                .orElseThrow(() ->
                        new SecurityException(
                                "Only the company's current administrator may reassign offers."));
    }

    private boolean datesLocked(InternshipOffer offer) {
        return applications.hasReservedDates(offer.getOfferId());
    }

    private static void validateSelection(List<Long> offerIds) {

        if (offerIds == null || offerIds.isEmpty()) {
            throw new IllegalArgumentException(
                    "Select at least one offer.");
        }

        Set<Long> selected = new HashSet<>();

        for (Long id : offerIds) {

            if (!selected.add(validOfferId(id))) {
                throw new IllegalArgumentException(
                        "An offer can only be selected once.");
            }
        }
    }

    private static Long validOfferId(Long offerId) {

        if (offerId == null || offerId <= 0) {
            throw new IllegalArgumentException(
                    "A valid offer ID is required.");
        }

        return offerId;
    }

    private CompanyRecruiter requireRecruiter(Principal caller) {

        return eligibleRecruiter(caller)
                .orElseThrow(() ->
                        new SecurityException(
                                "An active, verified company recruiter is required."));
    }

    private Optional<CompanyRecruiter> eligibleRecruiter(
            Principal caller) {

        return recruiterWithCompany(activeCaller(caller));
    }

    private static Optional<CompanyRecruiter> recruiterWithCompany(
            Optional<User> activeUser) {

        return activeUser
                .filter(CompanyRecruiter.class::isInstance)
                .map(CompanyRecruiter.class::cast)
                .filter(recruiter -> recruiter.getCompany() != null);
    }

    private void requireStudent(Principal caller) {

        if (browseEligibleStudent(caller).isEmpty()) {
            throw new SecurityException(
                    "An email-verified student is required.");
        }
    }

    private Optional<Student> browseEligibleStudent(
            Principal caller) {

        return authenticatedCaller(caller)
                .filter(Student.class::isInstance)
                .map(Student.class::cast)
                .filter(OfferControl::canBrowse);
    }

    private static boolean canBrowse(Student student) {
        return student.getEmailVerified() && (student.getAccountStatus() == AccountStatus.ACTIVE
                || student.getAccountStatus() == AccountStatus.PENDING);
    }

    private Optional<User> activeCaller(Principal caller) {

        return authenticatedCaller(caller)
                .filter(User::isActive);
    }

    private Optional<User> authenticatedCaller(Principal caller) {

        if (caller == null || caller.getName() == null) {
            return Optional.empty();
        }
        if (caller.getName().contains("@")) return users.findByEmailIgnoreCase(caller.getName());

        UUID userId;

        try {
            userId = UUID.fromString(caller.getName());
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }

        return users.findById(userId);
    }

    private static void validateDetails(OfferDetails details) {

        if (details == null) {
            throw new IllegalArgumentException(
                    "Offer details are required.");
        }

        validateText(details.getTitle(), "Title");
        validateText(details.getDescription(), "Description");
        validateText(details.getRequirements(), "Requirements");
        validateText(details.getLocation(), "Location");

        if (details.getInternshipType() == null) {
            throw new IllegalArgumentException(
                    "Internship type is required.");
        }

        LocalDate start = details.getStartDate();

        LocalDate end = details.getEndDate();

        if (start == null || end == null) {
            throw new IllegalArgumentException(
                    "Start and end dates are required.");
        }

        if (!end.isAfter(start)) {
            throw new IllegalArgumentException(
                    "The end date must be after the start date.");
        }
    }

    private static void validateText(
            String value, String label) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    label + " is required.");
        }

        if (value.length() > 255) {
            throw new IllegalArgumentException(
                    label + " must be at most 255 characters.");
        }
    }

    private static String trimmedOrNull(String value) {

        return value == null || value.isBlank()
                ? null : value.strip();
    }

    private static String keywordPattern(String keyword) {

        String text = trimmedOrNull(keyword);

        if (text == null) {
            return null;
        }

        return "%" + text.replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_") + "%";
    }

    private static OfferView toView(InternshipOffer offer) {

        return new OfferView(
                offer.getOfferId(),
                offer.getTitle(),
                offer.getDescription(),
                offer.getRequirements(),
                offer.getLocation(),
                offer.getInternshipType(),
                offer.getStartDate(),
                offer.getEndDate(),
                offer.getPublishedAt(),
                offer.getStatus(),
                companyId(offer),
                assignedRecruiterId(offer));
    }

    private static Long companyId(InternshipOffer offer) {

        return offer.getCompany() == null
                ? null
                : offer.getCompany().getCompanyId();
    }

    private static UUID assignedRecruiterId(
            InternshipOffer offer) {

        return offer.getAssignedRecruiter() == null
                ? null
                : offer.getAssignedRecruiter().getUserId();
    }
}
