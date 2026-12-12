package Internship.Management.System.account.profile;

import Internship.Management.System.account.ProfileData;
import Internship.Management.System.account.User;
import Internship.Management.System.account.UserRepository;
import Internship.Management.System.account.access.LoginControl;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProfileControl {
    public record ProfileUpdate(String firstName, String lastName, String phoneNumber) { }
    public record PasswordChange(String currentPassword, String newPassword, String confirmation) { }

    private final LoginControl login;
    private final UserRepository users;

    public ProfileControl(LoginControl login, UserRepository users) {
        this.login = login;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public ProfileData getProfile(Principal principal) {
        return login.requireUser(principal).getPersonalData();
    }

    @Transactional
    public ProfileData updateProfile(Principal principal, ProfileUpdate update) {
        if (update == null) throw invalid("Enter your profile details.");
        String first = requiredName(update.firstName(), "First name");
        String last = requiredName(update.lastName(), "Last name");
        String phone = update.phoneNumber() == null ? null : update.phoneNumber().strip();
        if (phone != null && phone.length() > 255) throw invalid("Phone number must be at most 255 characters.");
        User user = lockUser(principal);
        user.updateProfile(new ProfileData(first, last, user.getEmail(), phone == null || phone.isEmpty() ? null : phone));
        return user.getPersonalData();
    }

    @Transactional
    public void changePassword(Principal principal, PasswordChange change) {
        if (change == null || !validPassword(change.currentPassword())) throw invalid("Enter your current password.");
        User user = lockUser(principal);
        if (!user.verifyPassword(change.currentPassword())) throw invalid("The current password is incorrect.");
        if (!validPassword(change.newPassword())) throw invalid("The new password must contain 1 to 72 UTF-8 bytes.");
        if (!change.newPassword().equals(change.confirmation())) throw invalid("The new passwords do not match.");
        user.changePassword(change.newPassword());
    }

    private User lockUser(Principal principal) {
        if (principal == null || principal.getName() == null) throw unauthenticated();
        UUID id;
        try {
            id = UUID.fromString(principal.getName());
        } catch (IllegalArgumentException invalidId) {
            throw unauthenticated();
        }
        if (users.lockUser(id).isEmpty()) throw unauthenticated();
        return login.requireUser(principal);
    }

    private static String requiredName(String value, String label) {
        if (value == null || value.isBlank() || value.strip().length() > 255) {
            throw invalid(label + " is required and must be at most 255 characters.");
        }
        return value.strip();
    }

    private static boolean validPassword(String password) {
        return password != null && !password.isBlank() && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    private static ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException unauthenticated() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to continue.");
    }
}
