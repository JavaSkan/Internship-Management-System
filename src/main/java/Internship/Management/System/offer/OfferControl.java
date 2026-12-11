package Internship.Management.System.offer;

import Internship.Management.System.account.CompanyRecruiter;
import Internship.Management.System.account.Student;
import Internship.Management.System.account.User;
import Internship.Management.System.account.UserRepository;
import Internship.Management.System.internship.InternshipType;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class OfferControl implements IOfferManagement {
    private final OfferRepository offers;
    private final UserRepository users;
    private final ApplicationEventPublisher events;

    public OfferControl(OfferRepository offers, UserRepository users, ApplicationEventPublisher events) {
        this.offers = offers;
        this.users = users;
        this.events = events;
    }

    @Override
    public boolean canPublishOffer(Principal caller) {
        return eligibleRecruiter(caller).isPresent();
    }

    @Override
    @Transactional
    public OfferView publishOffer(Principal caller, OfferDetails details) {
        CompanyRecruiter recruiter = requireRecruiter(caller);
        validateDetails(details);

        var offer = new InternshipOffer(details, recruiter, recruiter.getCompany());
        offer.publish();
        var saved = toView(offers.saveAndFlush(offer));

        events.publishEvent(new OfferPublished(saved.offerId(), saved.companyId()));
        return saved;
    }

    @Override
    public List<OfferView> searchOpenOffers(Principal caller, String keyword, OfferFilters filters) {
        requireStudent(caller);
        String pattern = keywordPattern(keyword);
        String location = filters == null ? null : trimmedOrNull(filters.location());
        InternshipType type = filters == null ? null : filters.internshipType();

        List<InternshipOffer> matches = pattern == null && type == null && location == null
                ? offers.findOpenOffers()
                : offers.findMatchingOpenOffers(pattern, type, location);
        return matches.stream().map(OfferControl::toView).toList();
    }

    @Override
    public Optional<OfferView> getOpenOfferDetails(Principal caller, Long offerId) {
        requireStudent(caller);
        return getOfferDetails(offerId).filter(OfferView::isAvailable);
    }

    @Override
    public Optional<OfferView> getOfferDetails(Long offerId) {
        if (offerId == null || offerId <= 0) {
            throw new IllegalArgumentException("A valid offer ID is required.");
        }
        return offers.findById(offerId).map(OfferControl::toView);
    }

    @Override
    public List<OfferView> getAssignedOffers(Principal caller) {
        CompanyRecruiter recruiter = requireRecruiter(caller);
        Long companyId = recruiter.getCompany().getCompanyId();
        return offers.findByAssignedRecruiter_UserId(recruiter.getUserId()).stream()
                .map(OfferControl::toView)
                .filter(offer -> companyId.equals(offer.companyId()))
                .toList();
    }

    private CompanyRecruiter requireRecruiter(Principal caller) {
        return eligibleRecruiter(caller)
                .orElseThrow(() -> new SecurityException("An active, verified company recruiter is required."));
    }

    private Optional<CompanyRecruiter> eligibleRecruiter(Principal caller) {
        return activeCaller(caller)
                .filter(CompanyRecruiter.class::isInstance)
                .map(CompanyRecruiter.class::cast)
                .filter(recruiter -> recruiter.getCompany() != null);
    }

    private void requireStudent(Principal caller) {
        if (activeCaller(caller).filter(Student.class::isInstance).isEmpty()) {
            throw new SecurityException("An active, verified student is required.");
        }
    }

    private Optional<User> activeCaller(Principal caller) {
        // The caller comes from authentication and carries the account UUID.
        if (caller == null || caller.getName() == null) {
            return Optional.empty();
        }

        UUID userId;
        try {
            userId = UUID.fromString(caller.getName());
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }

        return users.findById(userId)
                .filter(User::isActive)
                .filter(user -> Boolean.TRUE.equals(user.getEmailVerified()));
    }

    private static void validateDetails(OfferDetails details) {
        if (details == null) {
            throw new IllegalArgumentException("Offer details are required.");
        }

        validateText(details.getTitle(), "Title");
        validateText(details.getDescription(), "Description");
        validateText(details.getRequirements(), "Requirements");
        validateText(details.getLocation(), "Location");
        if (details.getInternshipType() == null) {
            throw new IllegalArgumentException("Internship type is required.");
        }

        LocalDate start = details.getStartDate();
        LocalDate end = details.getEndDate();
        if (start == null || end == null) {
            throw new IllegalArgumentException("Start and end dates are required.");
        }
        if (start.isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("The start date cannot be in the past.");
        }
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("The end date must be after the start date.");
        }
    }

    private static void validateText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        if (value.length() > 255) {
            throw new IllegalArgumentException(label + " must be at most 255 characters.");
        }
    }

    private static String trimmedOrNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String keywordPattern(String keyword) {
        String text = trimmedOrNull(keyword);
        if (text == null) {
            return null;
        }
        return "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    private static OfferView toView(InternshipOffer offer) {
        return new OfferView(offer.getOfferId(), offer.getTitle(), offer.getDescription(),
                offer.getRequirements(), offer.getLocation(), offer.getInternshipType(),
                offer.getStartDate(), offer.getEndDate(), offer.getPublishedAt(), offer.getStatus(),
                offer.getCompany() == null ? null : offer.getCompany().getCompanyId(),
                offer.getAssignedRecruiter() == null ? null : offer.getAssignedRecruiter().getUserId());
    }
}
