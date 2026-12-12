package Internship.Management.System.offer;

import Internship.Management.System.account.UserRepository;
import Internship.Management.System.notification.INotificationManagement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class OfferNotificationListener {
    private static final Logger log = LoggerFactory.getLogger(OfferNotificationListener.class);

    private final OfferRepository offers;
    private final UserRepository users;
    private final ObjectProvider<INotificationManagement> notifications;

    public OfferNotificationListener(OfferRepository offers, UserRepository users,
                                     ObjectProvider<INotificationManagement> notifications) {
        this.offers = offers;
        this.users = users;
        this.notifications = notifications;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPublication(OfferPublished event) {
        var notificationService = notifications.getIfAvailable();
        if (notificationService == null) {
            log.warn("Offer publication notification requires the M5 notification service.");
            return;
        }
        offers.findById(event.offerId()).ifPresent(offer -> {
            var company = offer.getCompany();
            if (company != null && event.companyId().equals(company.getCompanyId())) {
                company.notifyOfferPublished(offer, notificationService);
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOfferChange(OfferNotification event) {
        var notificationService = notifications.getIfAvailable();
        if (notificationService == null) {
            log.warn("{} requires the M5 notification service.", event.event());
            return;
        }
        // An enclosing account or organization workflow may have erased recipients.
        for (var recipient : users.findAllById(event.recipientIds())) {
            notificationService.notifyUser(recipient.getUserId(), event.event(), event.offerIds());
        }
    }
}
