package Internship.Management.System.notification;

import Internship.Management.System.account.AccountStatus;
import Internship.Management.System.account.User;
import Internship.Management.System.account.UserRepository;
import Internship.Management.System.account.access.AccountPrincipal;
import Internship.Management.System.application.ApplicationPorts;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;

@Service
public class NotificationControl implements INotificationManagement, ApplicationPorts.Notifications {
    private final NotificationRepository notifications;
    private final UserRepository users;

    NotificationControl(NotificationRepository notifications, UserRepository users) {
        this.notifications = notifications;
        this.users = users;
    }

    @Override @Transactional
    public void notifyUser(UUID recipient, ApplicationPorts.Event event, long applicationId, String reason) {
        users.findById(recipient).filter(User::isActive)
                .ifPresent(user -> save(user, NotificationEvent.valueOf(event.name()), reason, applicationId));
    }

    @Override
    @Transactional
    public void notifyUser(User recipient, NotificationEvent event, Object details) {
        save(recipient, event, details, null);
    }

    private void save(User recipient, NotificationEvent event, Object details, Long applicationId) {
        String message = switch (event) {
            case REQUEST_SUBMITTED -> "A new request is awaiting your review.";
            case VERIFICATION_DECIDED -> {
                String body = "Your institution recorded a decision on your verification request.";
                if (details == AccountStatus.ACTIVE) {
                    body = "Your institution approved your account.";
                } else if (details == AccountStatus.REJECTED) {
                    body = "Your institution rejected your verification request.";
                }
                yield body;
            }
            case SUCCESSION_REJECTED -> "Your request to become the university administrator was rejected.";
            case TRANSFER_COMPLETED -> "You are now the administrator of the organization.";
            case OFFER_PUBLISHED -> "A company you follow published a new internship offer.";
            case OFFER_ARCHIVED -> "An internship offer you applied for was archived and your application was cancelled.";
            case APPLICATION_WITHDRAWN -> "An internship application you previously accepted was withdrawn.";
            case ACCEPTED -> "The recruiter accepted your internship application.";
            case REJECTED -> withReason("The recruiter rejected your internship application.", details);
            case STUDENT_CONFIRMED -> "A student confirmed an accepted internship application.";
            case APPROVED -> "The university approved an internship application and an internship was created.";
            case UNIVERSITY_REJECTED -> withReason("The university rejected an internship application.", details);
            case INTERNSHIP_CANCELLED -> withReason("An internship was cancelled.", details);
            case OFFERS_REASSIGNED -> {
                String body = "One or more internship offers were assigned to you.";
                if (details instanceof Collection<?> offerIds && !offerIds.isEmpty()
                        && offerIds.stream().allMatch(Long.class::isInstance)) {
                    int count = offerIds.size();
                    String offers = count == 1 ? " internship offer" : " internship offers";
                    body = "You have been assigned " + count + offers + ".";
                }
                yield body;
            }
            case ACCOUNT_DELETION_EFFECT -> "An account deletion affected records relevant to you.";
            case ORGANIZATION_CLOSED -> "An organization closure affected records relevant to you.";
        };
        Long offerId = event == NotificationEvent.OFFER_PUBLISHED && details instanceof Long id ? id : null;
        notifications.save(new Notification(recipient, event, message, applicationId, offerId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Notification> getUserNotifications(User user) {
        UUID recipientId = requireAuthenticatedUserId();
        if (user == null || !recipientId.equals(user.getUserId())) {
            throw new SecurityException("The inbox belongs to the signed-in user");
        }
        return notifications.findAllByRecipient_UserId(recipientId);
    }

    @Override
    @Transactional
    public Notification getNotificationDetails(Long id) {
        Notification notification = findOwnedNotification(id).getDetails();
        if (!Boolean.TRUE.equals(notification.getIsRead())) {
            notification.markAsRead();
        }
        return notification;
    }

    @Override
    @Transactional
    public void deleteNotification(Long id) {
        notifications.delete(findOwnedNotification(id));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int purgeNotificationsOwnedBy(UUID recipientId) {
        return notifications.deleteOwnedNotifications(Objects.requireNonNull(recipientId, "recipientId"));
    }

    private Notification findOwnedNotification(Long id) {
        UUID recipientId = requireAuthenticatedUserId();
        return notifications.findByNotificationIdAndRecipient_UserId(id, recipientId)
                .orElseThrow(() -> new NoSuchElementException("Notification not found"));
    }

    private UUID requireAuthenticatedUserId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AccountPrincipal account) return account.getUserId();
        throw new SecurityException("Sign in to view your notifications.");
    }

    private static String withReason(String message, Object details) {
        if (details instanceof String reason && !reason.isBlank()) {
            return message + " Reason: " + reason.strip();
        }
        return message;
    }

}
