package Internship.Management.System.notification;

import Internship.Management.System.account.AccountRegistry;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/notifications")
public class NotificationController {
    private final INotificationManagement notifications;
    private final AccountRegistry accounts;

    public NotificationController(INotificationManagement notifications, AccountRegistry accounts) {
        this.notifications = notifications;
        this.accounts = accounts;
    }

    public record BrowserNotification(Long id, String title, String message, Instant createdAt, boolean read,
                                      Long applicationId, Long offerId) { }

    @GetMapping("/data")
    public List<BrowserNotification> data(Principal principal) {
        return notifications.getUserNotifications(accounts.requireUser(principal)).stream()
                .map(NotificationController::browserNotification).toList();
    }

    @GetMapping("/{id}/data")
    public BrowserNotification message(@PathVariable Long id, Principal principal) {
        accounts.requireUser(principal);
        try {
            return browserNotification(notifications.getNotificationDetails(id));
        } catch (NoSuchElementException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found.");
        }
    }

    @PostMapping({"/{id}/remove", "/{id}/delete"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable Long id, Principal principal) {
        accounts.requireUser(principal);
        try {
            notifications.deleteNotification(id);
        } catch (NoSuchElementException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found.");
        }
    }

    private static BrowserNotification browserNotification(Notification message) {
        return new BrowserNotification(message.getNotificationId(), message.getTitle(), message.getMessage(),
                message.getCreatedAt(), Boolean.TRUE.equals(message.getIsRead()), message.getApplicationId(), message.getOfferId());
    }

    @GetMapping
    ResponseEntity<Void> inbox() {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create("/notifications/list.html")).build();
    }

    @GetMapping("/{id:[0-9]+}")
    ResponseEntity<Void> details(@PathVariable long id) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create("/notifications/details.html?id=" + id)).build();
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> notificationError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(error.getBody());
    }

    @ExceptionHandler(SecurityException.class)
    ResponseEntity<ProblemDetail> accessDenied() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "You cannot access these notifications."));
    }
}
