package Internship.Management.System.offer;

import Internship.Management.System.notification.INotificationManagement;

public interface OfferObserver {
    void onOfferPublished(InternshipOffer offer, INotificationManagement notifications);
}
