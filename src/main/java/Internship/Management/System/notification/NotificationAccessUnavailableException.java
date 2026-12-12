package Internship.Management.System.notification;

class NotificationAccessUnavailableException extends IllegalStateException {
    NotificationAccessUnavailableException() {
        super("Authenticated notification access is unavailable");
    }
}
