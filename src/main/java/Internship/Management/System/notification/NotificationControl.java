package Internship.Management.System.notification;

import Internship.Management.System.account.AccountStatus;
import Internship.Management.System.account.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;

@Service
public class NotificationControl implements INotificationManagement {
    private final NotificationRepository notifications;

    NotificationControl(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Override
    @Transactional
    public void notifyUser(User recipient, NotificationEvent event, Object details) {
        Message message = switch (event) {
            case REQUEST_SUBMITTED -> new Message("New request", "A new request is awaiting your review.");
            case VERIFICATION_DECIDED -> {
                String body = "Your institution recorded a decision on your verification request.";
                if (details == AccountStatus.ACTIVE) {
                    body = "Your institution approved your account.";
                } else if (details == AccountStatus.REJECTED) {
                    body = "Your institution rejected your verification request.";
                }
                yield new Message("Institutional verification decided", body);
            }
            case SUCCESSION_REJECTED -> new Message("Succession request rejected",
                    "Your request to become the university administrator was rejected.");
            case TRANSFER_COMPLETED -> new Message("Administration transferred",
                    "You are now the administrator of the organization.");
            case OFFER_PUBLISHED -> new Message("New internship offer",
                    "A company you follow published a new internship offer.");
            case OFFER_ARCHIVED -> new Message("Internship offer archived",
                    "An internship offer you applied for was archived and your application was cancelled.");
            case APPLICATION_WITHDRAWN -> new Message("Application withdrawn",
                    "An internship application you previously accepted was withdrawn.");
            case ACCEPTED -> new Message("Application accepted",
                    "The recruiter accepted your internship application.");
            case REJECTED -> new Message("Application rejected",
                    withReason("The recruiter rejected your internship application.", details));
            case STUDENT_CONFIRMED -> new Message("Application confirmed by student",
                    "A student confirmed an accepted internship application.");
            case APPROVED -> new Message("Application approved by university",
                    "The university approved an internship application and an internship was created.");
            case UNIVERSITY_REJECTED -> new Message("Application rejected by university",
                    withReason("The university rejected an internship application.", details));
            case INTERNSHIP_CANCELLED -> new Message("Internship cancelled",
                    withReason("An internship was cancelled.", details));
            case OFFERS_REASSIGNED -> {
                String body = "One or more internship offers were assigned to you.";
                if (details instanceof Collection<?> offerIds && !offerIds.isEmpty()
                        && offerIds.stream().allMatch(Long.class::isInstance)) {
                    int count = offerIds.size();
                    String offers = count == 1 ? " internship offer" : " internship offers";
                    body = "You have been assigned " + count + offers + ".";
                }
                yield new Message("Internship offers assigned", body);
            }
            case ACCOUNT_DELETION_EFFECT -> new Message("Records updated after account deletion",
                    "An account deletion affected records relevant to you.");
            case ORGANIZATION_CLOSED -> new Message("Organization closed",
                    "An organization closure affected records relevant to you.");
        };
        notifications.save(new Notification(recipient, message.title(), message.body()));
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
        // Wire IUserManagement here after M1 agrees the trusted current-user lookup.
        throw new NotificationAccessUnavailableException();
    }

    private static String withReason(String message, Object details) {
        if (details instanceof String reason && !reason.isBlank()) {
            return message + " Reason: " + reason.strip();
        }
        return message;
    }

    private record Message(String title, String body) {
    }
}
