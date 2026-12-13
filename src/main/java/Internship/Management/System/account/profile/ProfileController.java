package Internship.Management.System.account.profile;

import Internship.Management.System.account.ProfileData;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {
    private final ProfileControl profiles;
    private final ProfilePictureControl pictures;
    private final SecurityContextLogoutHandler logout = new SecurityContextLogoutHandler();

    public ProfileController(ProfileControl profiles, ProfilePictureControl pictures) {
        this.profiles = profiles;
        this.pictures = pictures;
    }

    @GetMapping
    public ProfileData getProfile(Principal principal) {
        return profiles.getProfile(principal);
    }

    @PostMapping
    public ProfileData updateProfile(Principal principal, @RequestBody ProfileControl.ProfileUpdate update) {
        return profiles.updateProfile(principal, update);
    }

    @GetMapping("/picture")
    public ResponseEntity<byte[]> picture(Principal principal) {
        return pictures.picture(principal).map(picture -> ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(picture.contentType())).cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff").body(picture.bytes()))
                .orElseGet(() -> ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build());
    }

    @PostMapping(value = "/picture", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void savePicture(Principal principal, @RequestParam("file") MultipartFile file) {
        pictures.save(principal, file);
    }

    @PostMapping("/picture/remove")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removePicture(Principal principal) {
        pictures.remove(principal);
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

    @ExceptionHandler(BadSqlGrammarException.class)
    ResponseEntity<ProblemDetail> pictureStorageError(BadSqlGrammarException exception) {
        String state = exception.getSQLException().getSQLState();
        if ("42P01".equals(state) || "42S02".equals(state)) {
            return ResponseEntity.of(ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                    "Profile picture storage has not been enabled for this database.")).build();
        }
        throw exception;
    }
}
