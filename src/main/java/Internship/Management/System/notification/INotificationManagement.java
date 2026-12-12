package Internship.Management.System.notification;
import Internship.Management.System.account.User;
/**
 * Declaration approved for M5. Persist the notification in the caller's existing
 * transaction, using the same database/transaction manager. Throw if unavailable.
 * No external delivery before commit; remote delivery needs a durable outbox.
 */
public interface INotificationManagement {
    void notifyUser(User recipient, String event, Object details);
}
