package Internship.Management.System.notification;

import java.util.List;
import java.util.UUID;

/** M5 implements delivery. Offer workflows provide IDs without account or organization snapshots. */
public interface INotificationManagement {
    enum OfferEvent { OFFER_PUBLISHED, OFFER_ARCHIVED, OFFERS_REASSIGNED }

    void notifyUser(UUID recipientId, OfferEvent event, List<Long> offerIds);
}
