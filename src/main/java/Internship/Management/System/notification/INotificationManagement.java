package Internship.Management.System.notification;

import Internship.Management.System.account.User;

import java.util.List;
import java.util.UUID;


public interface INotificationManagement {
    void notifyUser(User recipient, NotificationEvent event, Object details);


    List<Notification> getUserNotifications(User user);


    Notification getNotificationDetails(Long id);


    void deleteNotification(Long id);


    int purgeNotificationsOwnedBy(UUID recipientId);
}
