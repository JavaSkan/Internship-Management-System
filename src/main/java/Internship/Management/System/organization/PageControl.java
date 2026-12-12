package Internship.Management.System.organization;

import Internship.Management.System.account.UniversityAdmin;
import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.offer.OfferRepository;
import Internship.Management.System.offer.OfferStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.security.Principal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PageControl {
    public record OfferLink(long id, String title, String company, OfferStatus status) { }
    public record RepostPage(long universityId, String universityName, List<OfferLink> reposts, List<OfferLink> availableOffers) { }

    private final UniversityRepository universities;
    private final OfferRepository offers;
    private final EntityManager entities;

    public PageControl(UniversityRepository universities, OfferRepository offers, EntityManager entities) {
        this.universities = universities;
        this.offers = offers;
        this.entities = entities;
    }

    @Transactional(readOnly = true)
    public RepostPage getOwnRepostPage(Principal principal) {
        UniversityAdmin administrator = findAdministrator(requirePrincipal(principal));
        if (administrator == null || !administrator.isActive()) throw forbidden();
        University university = universities.findByAdministrator(administrator).orElseThrow(PageControl::forbidden);
        long universityId = university.getUniversityId();
        List<OfferLink> reposts = offers.findByRepostingUniversities_UniversityId(universityId).stream()
                .map(PageControl::offerLink).toList();
        var posted = reposts.stream().map(OfferLink::id).collect(Collectors.toSet());
        List<OfferLink> available = offers.findOpenOffers().stream()
                .filter(offer -> !posted.contains(offer.getOfferId())).map(PageControl::offerLink).toList();
        return new RepostPage(universityId, university.getName(), reposts, available);
    }

    @Transactional
    public void repost(Principal principal, long universityId, long offerId) {
        University university = requirePageAdministrator(principal, universityId);
        InternshipOffer offer = lockOffer(offerId);
        if (!offer.isOpen() || offer.getCompany() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only open offers can be reposted.");
        }
        university.addOfferLink(offer);
    }

    @Transactional
    public void removeRepost(Principal principal, long universityId, long offerId) {
        University university = requirePageAdministrator(principal, universityId);
        // A closed offer can still be unlinked from this page.
        university.removeOfferLink(lockOffer(offerId));
    }

    private University requirePageAdministrator(Principal principal, long universityId) {
        String name = requirePrincipal(principal);
        requirePositiveId(universityId);
        University university = entities.find(University.class, universityId, LockModeType.PESSIMISTIC_WRITE);
        if (university == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "University not found.");
        UniversityAdmin administrator = university.getAdministrator();
        if (administrator == null || !administrator.isActive()
                || !(administrator.getUserId().toString().equalsIgnoreCase(name)
                || administrator.getEmail().equalsIgnoreCase(name))) throw forbidden();
        return university;
    }

    private UniversityAdmin findAdministrator(String name) {
        UUID userId;
        try {
            userId = UUID.fromString(name);
        } catch (IllegalArgumentException exception) {
            // The existing controllers use either the account UUID or the account email as the principal name.
            return entities.createQuery("select a from UniversityAdmin a where lower(a.email) = :email", UniversityAdmin.class)
                    .setParameter("email", name.toLowerCase(Locale.ROOT)).getSingleResultOrNull();
        }
        return entities.find(UniversityAdmin.class, userId);
    }

    private InternshipOffer lockOffer(long offerId) {
        requirePositiveId(offerId);
        return offers.findForUpdate(offerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Internship offer not found."));
    }

    private static String requirePrincipal(Principal principal) {
        if (principal == null || principal.getName() == null || principal.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to manage university reposts.");
        }
        return principal.getName();
    }

    private static void requirePositiveId(long id) {
        if (id <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A positive ID is required.");
    }

    private static ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Only this university's active administrator can manage its reposts.");
    }

    private static OfferLink offerLink(InternshipOffer offer) {
        var company = offer.getCompany();
        return new OfferLink(offer.getOfferId(), offer.getTitle(), company == null ? null : company.getName(), offer.getStatus());
    }
}
