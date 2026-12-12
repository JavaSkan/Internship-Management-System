package Internship.Management.System.offer;

import Internship.Management.System.account.UserRepository;
import Internship.Management.System.notification.INotificationManagement;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class OfferNotificationListener {

    private final OfferRepository offers;
    private final UserRepository users;
    private final INotificationManagement notifications;

    public OfferNotificationListener(
            OfferRepository offers,
            UserRepository users,
            INotificationManagement notifications) {

        this.offers = offers;
        this.users = users;
        this.notifications = notifications;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPublication(OfferPublished event) {

        offers.findById(event.offerId()).ifPresent(offer -> {
            var company = offer.getCompany();

            if (company != null &&
                    event.companyId().equals(company.getCompanyId())) {

                company.notifyOfferPublished(offer, notifications);
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOfferChange(OfferNotification event) {

        for (var recipient : users.findAllById(event.recipientIds())) {
            notifications.notifyUser(
                    recipient,
                    event.event(),
                    event.offerIds());
        }
    }
}
