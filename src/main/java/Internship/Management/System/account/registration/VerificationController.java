package Internship.Management.System.account.registration;

import java.net.URI;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** An email link opens the static confirmation page without consuming its token. */
@RestController
public class VerificationController {
    @GetMapping("/accounts/verify")
    public ResponseEntity<Void> openVerificationPage(@RequestParam(required = false) String token) {
        return verificationPage(token);
    }

    static ResponseEntity<Void> verificationPage(String token) {
        String fragment = token != null && token.matches("[A-Za-z0-9_-]{43}")
                ? "#token=" + token : "#status=INVALID_LINK";
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create("/accounts/verification-result.html" + fragment))
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .build();
    }
}
