package Internship.Management.System.offer;

import Internship.Management.System.notification.INotificationManagement.OfferEvent;

import java.util.List;
import java.util.Set;
import java.util.UUID;

record OfferNotification(OfferEvent event, Set<UUID> recipientIds, List<Long> offerIds) {
}
