package Internship.Management.System.account.profile;

import Internship.Management.System.account.ProfileData;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {
    private final ProfileControl profiles;
    private final SecurityContextLogoutHandler logout = new SecurityContextLogoutHandler();

    public ProfileController(ProfileControl profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public ProfileData getProfile(Principal principal) {
        return profiles.getProfile(principal);
    }

    @PostMapping
    public ProfileData updateProfile(Principal principal, @RequestBody ProfileControl.ProfileUpdate update) {
        return profiles.updateProfile(principal, update);
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(Authentication authentication, @RequestBody ProfileControl.PasswordChange update,
                               HttpServletRequest request, HttpServletResponse response) {
        profiles.changePassword(authentication, update);
        logout.logout(request, response, authentication);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> error(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(exception.getBody());
    }
}
