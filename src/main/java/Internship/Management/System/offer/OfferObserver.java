package Internship.Management.System.offer;

/** Shared Observer contract; the notification implementation remains owned by M5. */
public interface OfferObserver {
    void onOfferPublished(InternshipOffer offer);
}
