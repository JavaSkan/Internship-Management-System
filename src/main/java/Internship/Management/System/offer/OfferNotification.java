package Internship.Management.System.offer;

import Internship.Management.System.notification.NotificationEvent;

import java.util.List;
import java.util.Set;
import java.util.UUID;

record OfferNotification(NotificationEvent event, Set<UUID> recipientIds, List<Long> offerIds) {
}
