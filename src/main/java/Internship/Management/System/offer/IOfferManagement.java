package Internship.Management.System.offer;

import java.security.Principal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface IOfferManagement {
    enum Removal { DELETED, ARCHIVED }

    boolean canPublishOffer(Principal caller);

    OfferView publishOffer(Principal caller, OfferDetails details);

    List<OfferView> searchOpenOffers(Principal caller, String keyword, OfferFilters filters);

    OfferBrowsePage browseOffers(Principal caller, String keyword, OfferFilters filters, int page);

    Optional<OfferView> getOpenOfferDetails(Principal caller, Long offerId);

    /** For trusted application and internship components, including historical lookups. */
    Optional<OfferView> getOfferDetails(Long offerId);

    List<OfferView> getAssignedOffers(Principal caller);

    OfferManagementDetails getManagementDetails(Principal caller, Long offerId);

    OfferView editOffer(Principal caller, Long offerId, OfferDetails details);

    OfferView closeOffer(Principal caller, Long offerId);

    OfferView reopenOffer(Principal caller, Long offerId);

    Removal deleteOffer(Principal caller, Long offerId, boolean confirmed);

    OfferReassignmentOptions getReassignmentOptions(Principal caller);

    List<OfferView> reassignOffers(Principal caller, List<Long> offerIds, UUID targetRecruiterId);

    /** M1 calls this in its authorized deletion or promotion transaction before changing the account. */
    void detachRecruiterReferences(UUID recruiterId);

    /** M3 calls this after handling internships and uses the returned students in its closure notice. */
    Set<UUID> removeCompanyOffers(Long companyId);

    /** M3 calls this in its authorized closure transaction before deleting the university. */
    void removeUniversityReposts(Long universityId);
}
