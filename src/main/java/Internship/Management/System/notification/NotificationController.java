package Internship.Management.System.notification;

import Internship.Management.System.account.User;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.NoSuchElementException;

@Controller
@RequestMapping("/notifications")
public class NotificationController {
    private static final String INBOX_VIEW = "notifications/list";
    private final INotificationManagement notifications;

    public NotificationController(INotificationManagement notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public ModelAndView inbox(@RequestAttribute(name = "authenticatedUser", required = false) User user) {
        if (user == null) {
            return inboxError(HttpStatus.UNAUTHORIZED, "Sign in to view your notifications.");
        }
        return new ModelAndView(INBOX_VIEW, "notifications", notifications.getUserNotifications(user));
    }

    @GetMapping("/{id}")
    public ModelAndView details(@PathVariable("id") Long id) {
        return new ModelAndView("notifications/details", "notification", notifications.getNotificationDetails(id));
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable("id") Long id, RedirectAttributes redirect) {
        notifications.deleteNotification(id);
        redirect.addFlashAttribute("successMessage", "Notification deleted.");
        return "redirect:/notifications";
    }

    @ExceptionHandler(NoSuchElementException.class)
    ModelAndView notificationNotFound() {
        return inboxError(HttpStatus.NOT_FOUND, "Notification not found.");
    }

    @ExceptionHandler(SecurityException.class)
    ModelAndView accessDenied() {
        return inboxError(HttpStatus.FORBIDDEN, "You cannot access these notifications.");
    }

    @ExceptionHandler(NotificationAccessUnavailableException.class)
    ModelAndView accessUnavailable() {
        return inboxError(HttpStatus.SERVICE_UNAVAILABLE, "Notification access is temporarily unavailable.");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ModelAndView invalidIdentifier() {
        return inboxError(HttpStatus.BAD_REQUEST, "Invalid notification identifier.");
    }

    private ModelAndView inboxError(HttpStatus status, String message) {
        var view = new ModelAndView(INBOX_VIEW, "notifications", List.of());
        view.addObject("errorMessage", message);
        view.setStatus(status);
        return view;
    }
}
