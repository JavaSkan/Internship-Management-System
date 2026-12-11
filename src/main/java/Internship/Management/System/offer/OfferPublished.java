package Internship.Management.System.offer;

/** Subscribe with a transactional AFTER_COMMIT listener to notify company followers. */
public record OfferPublished(Long offerId, Long companyId) {
}
