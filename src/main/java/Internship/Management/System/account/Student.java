package Internship.Management.System.account;

import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.notification.INotificationManagement.OfferEvent;
import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.offer.OfferObserver;
import jakarta.persistence.Entity;

import java.util.List;

@Entity
public class Student extends User implements OfferObserver {
    @Override
    public void onOfferPublished(InternshipOffer offer, INotificationManagement notifications) {
        notifications.notifyUser(getUserId(), OfferEvent.OFFER_PUBLISHED, List.of(offer.getOfferId()));
    }
}
